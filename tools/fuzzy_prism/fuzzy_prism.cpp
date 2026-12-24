// Generates fuzzy-pinyin (zh/z, ch/c, sh/s) variants of Yuyan IME's prebuilt
// Rime prism files. The output keeps the original dict/schema checksums so the
// engine reuses it without rebuilding the prism.
//
// Build (host tool, not part of the APK):
//   clang++ -std=c++17 -O2 -o fuzzy_prism fuzzy_prism.cpp
// Usage:
//   fuzzy_prism <schema> <ref_pinyin.prism.bin> <in.prism.bin> <out.prism.bin>

#include <algorithm>
#include <cctype>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <fstream>
#include <map>
#include <set>
#include <string>
#include <vector>

#include "darts.h"

namespace {

constexpr float kFuzzyPenalty = -0.6931471805599453f;  // log(0.5)
constexpr int kNormalSpelling = 0;
constexpr int kFuzzySpelling = 1;
constexpr int kAbbreviation = 2;

struct Desc {
  int32_t syllable_id;
  int32_t type;
  float credibility;
};

struct Prism {
  uint32_t dict_cs = 0;
  uint32_t schema_cs = 0;
  uint32_t num_syllables = 0;
  uint32_t num_spellings = 0;
  uint32_t da_size = 0;
  std::string alphabet;
  std::vector<uint32_t> units;
  std::vector<std::vector<Desc>> items;
};

uint32_t read_u32(const std::vector<char>& d, size_t off) {
  uint32_t v;
  std::memcpy(&v, d.data() + off, 4);
  return v;
}

int32_t read_i32(const std::vector<char>& d, size_t off) {
  int32_t v;
  std::memcpy(&v, d.data() + off, 4);
  return v;
}

uint32_t unit_offset(uint32_t u) {
  return (u >> 10) << ((u & (1u << 9)) >> 6);
}

uint32_t unit_label(uint32_t u) { return u & ((1u << 31) | 0xFFu); }

bool load_prism(const std::string& path, Prism* p) {
  std::ifstream in(path, std::ios::binary);
  if (!in) return false;
  std::vector<char> d((std::istreambuf_iterator<char>(in)),
                      std::istreambuf_iterator<char>());
  if (d.size() < 316) return false;
  p->dict_cs = read_u32(d, 32);
  p->schema_cs = read_u32(d, 36);
  p->num_syllables = read_u32(d, 40);
  p->num_spellings = read_u32(d, 44);
  p->da_size = read_u32(d, 48);
  int32_t da_off = read_i32(d, 52);
  int32_t sm_off = read_i32(d, 56);
  p->alphabet.assign(d.data() + 60);
  size_t da_abs = 52 + da_off;
  size_t sm_abs = 56 + sm_off;
  if (da_abs + p->da_size * 4 > d.size()) return false;
  p->units.resize(p->da_size);
  std::memcpy(p->units.data(), d.data() + da_abs, p->da_size * 4);
  uint32_t sm_size = read_u32(d, sm_abs);
  p->items.resize(sm_size);
  for (uint32_t i = 0; i < sm_size; ++i) {
    size_t base = sm_abs + 4 + i * 8;
    uint32_t size = read_u32(d, base);
    int32_t off = read_i32(d, base + 4);
    size_t at = base + 4 + off;
    for (uint32_t j = 0; j < size; ++j) {
      size_t db = at + j * 16;
      Desc desc;
      desc.syllable_id = read_i32(d, db);
      desc.type = read_i32(d, db + 4);
      std::memcpy(&desc.credibility, d.data() + db + 8, 4);
      p->items[i].push_back(desc);
    }
  }
  return true;
}

void enumerate_keys(const Prism& p, std::map<std::string, uint32_t>* out) {
  const auto& units = p.units;
  size_t n = units.size();
  std::string prefix;
  auto dfs = [&](auto&& self, uint32_t id) -> void {
    uint32_t unit = units[id];
    if ((unit >> 8) & 1) {
      uint32_t leaf = id ^ unit_offset(unit);
      if (leaf < n) (*out)[prefix] = units[leaf] & 0x7FFFFFFFu;
    }
    for (char ch : p.alphabet) {
      uint32_t cid = id ^ unit_offset(unit) ^ static_cast<unsigned char>(ch);
      if (cid < n && unit_label(units[cid]) == static_cast<unsigned char>(ch)) {
        prefix.push_back(ch);
        self(self, cid);
        prefix.pop_back();
      }
    }
  };
  dfs(dfs, 0);
}

enum class Kind {
  None,
  ZhToZ,
  ZToZh,
  ChToC,
  CToCh,
  ShToS,
  SToSh,
};

Kind fuzzy_kind(const std::string& s) {
  if (s.rfind("zh", 0) == 0) return Kind::ZhToZ;
  if (s.rfind("z", 0) == 0) return Kind::ZToZh;
  if (s.rfind("ch", 0) == 0) return Kind::ChToC;
  if (s.rfind("c", 0) == 0) return Kind::CToCh;
  if (s.rfind("sh", 0) == 0) return Kind::ShToS;
  if (s.rfind("s", 0) == 0) return Kind::SToSh;
  return Kind::None;
}

std::string fuzzy_syllable(const std::string& s, Kind k) {
  switch (k) {
    case Kind::ZhToZ:
      return "z" + s.substr(2);
    case Kind::ZToZh:
      return "zh" + s.substr(1);
    case Kind::ChToC:
      return "c" + s.substr(2);
    case Kind::CToCh:
      return "ch" + s.substr(1);
    case Kind::ShToS:
      return "s" + s.substr(2);
    case Kind::SToSh:
      return "sh" + s.substr(1);
    default:
      return s;
  }
}

bool starts_with(const std::string& s, const char* prefix) {
  return s.rfind(prefix, 0) == 0;
}

std::string transform_pinyin(const std::string& k, Kind kind) {
  switch (kind) {
    case Kind::ZhToZ:
      return starts_with(k, "zh") ? "z" + k.substr(2) : k;
    case Kind::ZToZh:
      return (starts_with(k, "z") && !starts_with(k, "zh")) ? "zh" + k.substr(1)
                                                             : k;
    case Kind::ChToC:
      return starts_with(k, "ch") ? "c" + k.substr(2) : k;
    case Kind::CToCh:
      return (starts_with(k, "c") && !starts_with(k, "ch")) ? "ch" + k.substr(1)
                                                             : k;
    case Kind::ShToS:
      return starts_with(k, "sh") ? "s" + k.substr(2) : k;
    case Kind::SToSh:
      return (starts_with(k, "s") && !starts_with(k, "sh")) ? "sh" + k.substr(1)
                                                             : k;
    default:
      return k;
  }
}

std::string insert_h_after_first(const std::string& k) {
  // k starts with the T9 key for z/c/s (W/A/P). Insert the T9 key for h (G)
  // when the following character is an uppercase T9 code, otherwise 'h'.
  bool upper = k.size() > 1 && std::isupper(static_cast<unsigned char>(k[1]));
  return k.substr(0, 1) + (upper ? "G" : "h") + k.substr(1);
}

std::string transform_t9(const std::string& k, Kind kind) {
  switch (kind) {
    case Kind::ZhToZ:
      if (starts_with(k, "zh") || starts_with(k, "zG")) return "z" + k.substr(2);
      if (starts_with(k, "Wh") || starts_with(k, "WG")) return "W" + k.substr(2);
      return k;
    case Kind::ZToZh:
      if (starts_with(k, "z") && !starts_with(k, "zG")) return "zh" + k.substr(1);
      if (starts_with(k, "W") && !starts_with(k, "Wh") && !starts_with(k, "WG"))
        return insert_h_after_first(k);
      return k;
    case Kind::ChToC:
      if (starts_with(k, "ch") || starts_with(k, "cG")) return "c" + k.substr(2);
      if (starts_with(k, "Ah") || starts_with(k, "AG")) return "A" + k.substr(2);
      return k;
    case Kind::CToCh:
      if (starts_with(k, "c") && !starts_with(k, "cG")) return "ch" + k.substr(1);
      if (starts_with(k, "A") && !starts_with(k, "Ah") && !starts_with(k, "AG"))
        return insert_h_after_first(k);
      return k;
    case Kind::ShToS:
      if (starts_with(k, "sh") || starts_with(k, "sG")) return "s" + k.substr(2);
      if (starts_with(k, "Ph") || starts_with(k, "PG")) return "P" + k.substr(2);
      return k;
    case Kind::SToSh:
      if (starts_with(k, "s") && !starts_with(k, "sG")) return "sh" + k.substr(1);
      if (starts_with(k, "P") && !starts_with(k, "Ph") && !starts_with(k, "PG"))
        return insert_h_after_first(k);
      return k;
    default:
      return k;
  }
}

std::string initial_key(const std::string& schema, const char* initial) {
  std::string s(initial);
  if (schema == "double_pinyin_abc") {
    if (s == "zh") return "a";
    if (s == "ch") return "e";
    if (s == "sh") return "v";
  } else if (schema == "double_pinyin_ziguang") {
    if (s == "zh") return "u";
    if (s == "ch") return "a";
    if (s == "sh") return "i";
  } else {
    if (s == "zh") return "v";
    if (s == "ch") return "i";
    if (s == "sh") return "u";
  }
  return s;
}

const char* target_initial(Kind kind) {
  switch (kind) {
    case Kind::ZhToZ:
    case Kind::ZToZh:
      return kind == Kind::ZhToZ ? "z" : "zh";
    case Kind::ChToC:
    case Kind::CToCh:
      return kind == Kind::ChToC ? "c" : "ch";
    case Kind::ShToS:
    case Kind::SToSh:
      return kind == Kind::ShToS ? "s" : "sh";
    default:
      return "";
  }
}

std::string transform_double_pinyin(const std::string& schema,
                                    const std::string& k, Kind kind) {
  std::string init = initial_key(schema, target_initial(kind));
  return k.size() > 1 ? init + k.substr(1) : init;
}

void add_desc(std::vector<Desc>* list, const Desc& d) {
  for (auto& e : *list) {
    if (e.syllable_id == d.syllable_id) {
      if (d.type < e.type) e.type = d.type;
      if (d.credibility > e.credibility) e.credibility = d.credibility;
      return;
    }
  }
  list->push_back(d);
}

bool write_prism(const std::string& path, const Prism& src,
                 const std::map<std::string, std::vector<Desc>>& spellings) {
  std::vector<const char*> keys;
  std::vector<size_t> lengths;
  std::vector<int> values;
  keys.reserve(spellings.size());
  lengths.reserve(spellings.size());
  values.reserve(spellings.size());
  int idx = 0;
  for (const auto& kv : spellings) {
    keys.push_back(kv.first.c_str());
    lengths.push_back(kv.first.size());
    values.push_back(idx++);
  }
  Darts::DoubleArray trie;
  if (trie.build(keys.size(), keys.data(), lengths.data(), values.data()) != 0) {
    std::fprintf(stderr, "darts build failed\n");
    return false;
  }
  size_t da_size = trie.size();
  size_t da_bytes = trie.total_size();

  // Layout: metadata(316) | double array | spelling map | descriptors
  size_t da_abs = 316;
  size_t sm_abs = da_abs + da_bytes;
  size_t sm_bytes = 4 + spellings.size() * 8;
  size_t desc_abs = sm_abs + sm_bytes;
  size_t desc_total = 0;
  for (const auto& kv : spellings) desc_total += kv.second.size();
  size_t total = desc_abs + desc_total * 16;

  std::vector<char> out(total, 0);
  std::memcpy(out.data(), "Rime::Prism/3.0", 15);
  auto put_u32 = [&](size_t off, uint32_t v) { std::memcpy(out.data() + off, &v, 4); };
  auto put_i32 = [&](size_t off, int32_t v) { std::memcpy(out.data() + off, &v, 4); };
  put_u32(32, src.dict_cs);
  put_u32(36, src.schema_cs);
  put_u32(40, src.num_syllables);
  put_u32(44, static_cast<uint32_t>(spellings.size()));
  put_u32(48, static_cast<uint32_t>(da_size));
  put_i32(52, static_cast<int32_t>(da_abs) - 52);
  put_i32(56, static_cast<int32_t>(sm_abs) - 56);
  std::set<char> alphabet;
  for (const auto& kv : spellings)
    for (char c : kv.first) alphabet.insert(c);
  size_t apos = 60;
  for (char c : alphabet) out[apos++] = c;
  out[apos] = '\0';

  std::memcpy(out.data() + da_abs, trie.array(), da_bytes);

  put_u32(sm_abs, static_cast<uint32_t>(spellings.size()));
  size_t desc_pos = desc_abs;
  size_t i = 0;
  for (const auto& kv : spellings) {
    size_t item_base = sm_abs + 4 + i * 8;
    put_u32(item_base, static_cast<uint32_t>(kv.second.size()));
    put_i32(item_base + 4, static_cast<int32_t>(desc_pos) - static_cast<int32_t>(item_base + 4));
    for (const auto& d : kv.second) {
      put_i32(desc_pos, d.syllable_id);
      put_i32(desc_pos + 4, d.type);
      std::memcpy(out.data() + desc_pos + 8, &d.credibility, 4);
      put_i32(desc_pos + 12, 0);
      desc_pos += 16;
    }
    ++i;
  }

  std::ofstream ofs(path, std::ios::binary);
  if (!ofs) return false;
  ofs.write(out.data(), static_cast<std::streamsize>(out.size()));
  return static_cast<bool>(ofs);
}

}  // namespace

int main(int argc, char** argv) {
  if (argc != 5) {
    std::fprintf(stderr,
                 "usage: %s <schema> <ref_pinyin.prism.bin> <in.prism.bin> "
                 "<out.prism.bin>\n",
                 argv[0]);
    return 1;
  }
  std::string schema = argv[1];
  Prism ref, src;
  if (!load_prism(argv[2], &ref) || !load_prism(argv[3], &src)) {
    std::fprintf(stderr, "failed to load prism\n");
    return 1;
  }
  std::map<std::string, uint32_t> ref_keys, src_keys;
  enumerate_keys(ref, &ref_keys);
  enumerate_keys(src, &src_keys);

  // syllable id -> pinyin syllable name (from the reference pinyin prism)
  std::map<int32_t, std::string> syllable_name;
  for (const auto& kv : ref_keys) {
    for (const auto& d : ref.items[kv.second]) {
      if (d.type == kNormalSpelling) syllable_name[d.syllable_id] = kv.first;
    }
  }
  std::set<std::string> syllable_set;
  for (const auto& kv : syllable_name) syllable_set.insert(kv.second);

  // Original spellings: key -> descriptors
  std::map<std::string, std::vector<Desc>> spellings;
  for (const auto& kv : src_keys) {
    spellings[kv.first] = src.items[kv.second];
  }

  bool is_pinyin = schema == "pinyin";
  bool is_t9 = schema == "t9_pinyin";
  bool is_ls17 = schema == "double_pinyin_ls17";
  bool is_double = schema.rfind("double_pinyin_", 0) == 0 && !is_ls17;

  if (is_pinyin || is_t9 || is_double) {
    std::map<std::string, std::vector<Desc>> additions;
    for (const auto& kv : spellings) {
      for (const auto& d : kv.second) {
        auto it = syllable_name.find(d.syllable_id);
        if (it == syllable_name.end()) continue;
        Kind kind = fuzzy_kind(it->second);
        if (kind == Kind::None) continue;
        std::string nk;
        if (is_pinyin)
          nk = transform_pinyin(kv.first, kind);
        else if (is_t9)
          nk = transform_t9(kv.first, kind);
        else
          nk = transform_double_pinyin(schema, kv.first, kind);
        Desc nd{d.syllable_id, d.type == kNormalSpelling ? kFuzzySpelling : d.type,
                d.credibility + kFuzzyPenalty};
        add_desc(&additions[nk], nd);
      }
    }
    for (const auto& kv : additions) {
      auto& target = spellings[kv.first];
      for (const auto& d : kv.second) add_desc(&target, d);
    }
  } else if (is_ls17) {
    // ls17 mixes full pinyin, double pinyin and mixed-case spellings; add fuzzy
    // descriptors to the existing spellings of the fuzzy variant syllable, plus
    // full-pinyin keys for variants that are not syllables themselves.
    std::map<int32_t, std::vector<std::string>> keys_of_syllable;
    for (const auto& kv : spellings) {
      for (const auto& d : kv.second) keys_of_syllable[d.syllable_id].push_back(kv.first);
    }
    std::map<std::string, int32_t> name_to_id;
    for (const auto& kv : syllable_name) name_to_id[kv.second] = kv.first;
    std::map<std::string, std::vector<Desc>> additions;
    for (const auto& kv : syllable_name) {
      int32_t sid = kv.first;
      const std::string& s = kv.second;
      Kind kind = fuzzy_kind(s);
      if (kind == Kind::None) continue;
      std::string fs = fuzzy_syllable(s, kind);
      auto target_it = name_to_id.find(fs);
      if (target_it != name_to_id.end()) {
        // fuzzy variant is a real syllable: mirror its spellings onto this one
        for (const auto& k : keys_of_syllable[target_it->second]) {
          for (const auto& d : spellings[k]) {
            if (d.syllable_id != target_it->second) continue;
            Desc nd{sid, d.type == kNormalSpelling ? kFuzzySpelling : d.type,
                    d.credibility + kFuzzyPenalty};
            add_desc(&additions[k], nd);
          }
        }
      } else {
        // non-syllable variant (e.g. zuang): add as a full-pinyin key
        Desc nd{sid, kFuzzySpelling, kFuzzyPenalty};
        add_desc(&additions[fs], nd);
      }
    }
    for (const auto& kv : additions) {
      auto& target = spellings[kv.first];
      for (const auto& d : kv.second) add_desc(&target, d);
    }
  } else {
    std::fprintf(stderr, "unsupported schema: %s\n", schema.c_str());
    return 1;
  }

  if (!write_prism(argv[4], src, spellings)) {
    std::fprintf(stderr, "failed to write prism\n");
    return 1;
  }
  std::printf("%s: %zu spellings -> %zu spellings\n", schema.c_str(),
              src_keys.size(), spellings.size());
  return 0;
}
