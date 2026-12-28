// Neon Box engine host: loads one libretro core and runs it. GPL-3.0-or-later.
#include "common.h"
#include <dlfcn.h>
#include <sys/stat.h>
#include <algorithm>
#include <chrono>
#include <cmath>
#include <condition_variable>
#include <thread>
#ifdef __ANDROID__
#include <android/log.h>
#endif

Engine* Engine::self = nullptr;
static int lastRot = 0;
uintptr_t glCurrentFbo(); retro_proc_address_t glProc(const char*);
static FILE* gLog = nullptr; static std::mutex gLogM; static size_t gLogBytes = 0;
static void logv(const char* tag, const char* fmt, va_list ap) {
  char b[2048]; vsnprintf(b, sizeof b, fmt, ap); size_t n = strlen(b); while (n && b[n-1] == '\n') b[--n] = 0;
#ifdef __ANDROID__
  __android_log_print(ANDROID_LOG_INFO, "NeonBox", "%s %s", tag, b);
#endif
  std::lock_guard<std::mutex> l(gLogM);
  if (gLog && gLogBytes < 4u << 20) { gLogBytes += n; fprintf(gLog, "%s %s\n", tag, b); fflush(gLog); }
#ifndef __ANDROID__
  if (getenv("NB_VERBOSE")) fprintf(stderr, "%s %s\n", tag, b);
#endif
}
void nbLog(const char* f, ...) { va_list a; va_start(a, f); logv("[nb]", f, a); va_end(a); }
static void RETRO_CALLCONV coreLog(enum retro_log_level l, const char* f, ...) {
  if (l == RETRO_LOG_DEBUG) return; va_list a; va_start(a, f); logv(l >= RETRO_LOG_WARN ? "[core!]" : "[core]", f, a); va_end(a); }

std::string jsonEsc(const std::string& s) { std::string o; for (unsigned char c : s) {
  if (c == '"' || c == '\\') { o += '\\'; o += (char)c; } else if (c == '\n') o += "\\n"; else if (c < 32) o += ' '; else o += (char)c; } return o; }

using Clock = std::chrono::steady_clock;


struct Engine::Core {
  void* lib = nullptr;
#define F(n) decltype(&::n) n = nullptr;
  F(retro_init) F(retro_deinit) F(retro_api_version) F(retro_get_system_info) F(retro_get_system_av_info) F(retro_set_environment)
  F(retro_set_video_refresh) F(retro_set_audio_sample) F(retro_set_audio_sample_batch) F(retro_set_input_poll) F(retro_set_input_state)
  F(retro_set_controller_port_device) F(retro_reset) F(retro_run) F(retro_serialize_size) F(retro_serialize) F(retro_unserialize)
  F(retro_load_game) F(retro_unload_game) F(retro_get_memory_data) F(retro_get_memory_size)
#undef F
  bool open(const std::string& p, std::string& err) {
    lib = dlopen(p.c_str(), RTLD_NOW | RTLD_LOCAL); if (!lib) { err = dlerror(); return false; }
#define F(n) n = (decltype(n))dlsym(lib, #n); if (!n) { err = "missing " #n; return false; }
    F(retro_init) F(retro_deinit) F(retro_api_version) F(retro_get_system_info) F(retro_get_system_av_info) F(retro_set_environment)
    F(retro_set_video_refresh) F(retro_set_audio_sample) F(retro_set_audio_sample_batch) F(retro_set_input_poll) F(retro_set_input_state)
    F(retro_set_controller_port_device) F(retro_reset) F(retro_run) F(retro_serialize_size) F(retro_serialize) F(retro_unserialize)
    F(retro_load_game) F(retro_unload_game) F(retro_get_memory_data) F(retro_get_memory_size)
#undef F
    return true; }
};

Rect Layout::fit(int w, int h) const {
  float ga = gameAspect; int bw = baseW, bh = baseH; if (rotation & 1) { ga = 1.f / ga; std::swap(bw, bh); }
  float W = (float)w, H = (float)h, rw, rh;
  bool portrait = h > w && portraitTop >= 0;
  if (aspect == 1 && !portrait) return {0, 0, W, H};
  rw = W; rh = W / ga; if (rh > H) { rh = H; rw = H * ga; }
  if (aspect == 2 && bh > 0) { int k = std::max(1, (int)(rh / bh)); rh = (float)k * bh; rw = rh * ga; }
  float x = floorf((W - rw) / 2), y = portrait ? std::min(floorf(portraitTop * H), floorf((H - rh) / 2)) : floorf((H - rh) / 2);
  return {x, y, x + rw, y + rh};
}

Engine::Engine(GameConfig c, EngineEvents e) : cfg(std::move(c)), ev(std::move(e)), c_(new Core) {
  self = this; if (!cfg.logFile.empty()) { gLog = fopen(cfg.logFile.c_str(), "w"); gLogBytes = 0; } }

Engine::~Engine() = default;
void Engine::post(std::function<void()> f) { std::lock_guard<std::mutex> l(qm_); q_.push_back(std::move(f)); }
void Engine::drain() { for (;;) { std::function<void()> f; { std::lock_guard<std::mutex> l(qm_); if (q_.empty()) return; f = std::move(q_.front()); q_.pop_front(); } f(); } }

void Engine::setWindow(NBWindow* w, int width, int height) {
  auto done = std::make_shared<std::pair<std::mutex, std::condition_variable>>(); auto flag = std::make_shared<bool>(false);
  post([=, this] { winW_ = width; winH_ = height; if (video) video->setWindow(w, width, height);
    { std::lock_guard<std::mutex> l(done->first); *flag = true; } done->second.notify_all(); });
  if (!alive_) return;                     // applied as soon as the game has loaded
  std::unique_lock<std::mutex> l(done->first);
  // The surface must not be touched after surfaceDestroyed returns, so wait for the thread to let go.
  while (!*flag && alive_) done->second.wait_for(l, std::chrono::milliseconds(20));
}
void Engine::setButton(unsigned p, unsigned id, bool d) { if (p >= 8 || id > 15) return; if (d) { btn_[p] |= 1u << id; btnHit_[p] |= 1u << id; } else btn_[p] &= ~(1u << id); }
void Engine::setAxis(unsigned p, unsigned s, float x, float y) { if (p >= 8 || s > 2) return; auto q = [](float v) { return (int16_t)std::clamp(v * 32767.f, -32767.f, 32767.f); }; ax_[p][s][0] = q(x); ax_[p][s][1] = q(y); }
void Engine::setPointer(float x, float y, bool d) { px_ = x; py_ = y; pd_ = d; }
void Engine::setPaused(bool p) { paused_ = p; audio_.setPaused(p); if (p) post([this] { saveSram(); }); }

// ---- options ----
void Engine::addOption(const char* key, Opt o) {
  if (o.values.empty()) return; if (o.def.empty()) o.def = o.values[0].first; o.value = o.def;
  auto it = cfg.options.find(key); if (it != cfg.options.end()) for (auto& v : o.values) if (v.first == it->second) { o.value = v.first; break; }
  if (!opts_.count(key)) optOrder_.push_back(key); opts_[key] = std::move(o); }
void Engine::setOption(const std::string& k, const std::string& v) { cfg.options[k] = v; auto it = opts_.find(k); if (it != opts_.end() && it->second.value != v) { it->second.value = v; optsDirty_ = true; } }
std::string Engine::optionsJson() { std::string s = "["; bool first = true;
  for (auto& k : optOrder_) { auto& o = opts_[k]; if (!first) s += ","; first = false; auto cit = cats_.find(o.cat);
    s += "{\"k\":\"" + jsonEsc(k) + "\",\"n\":\"" + jsonEsc(o.desc) + "\",\"i\":\"" + jsonEsc(o.info) + "\",\"c\":\"" + jsonEsc(cit == cats_.end() ? "" : cit->second.first) + "\",\"d\":\"" + jsonEsc(o.def) + "\",\"v\":\"" + jsonEsc(o.value) + "\",\"o\":[";
    for (size_t i = 0; i < o.values.size(); i++) s += (i ? ",[\"" : "[\"") + jsonEsc(o.values[i].first) + "\",\"" + jsonEsc(o.values[i].second) + "\"]"; s += "]}"; }
  return s + "]"; }

// ---- environment ----
bool Engine::environment(unsigned cmd, void* data) { return self->env(cmd, data); }
static const char* S(const char* s) { return s ? s : ""; }

static bool RETRO_CALLCONV rumble(unsigned port, enum retro_rumble_effect e, uint16_t s) {
  static uint16_t last[8][2]; if (port >= 8) return false; int i = e == RETRO_RUMBLE_STRONG ? 0 : 1; if (last[port][i] == s) return true; last[port][i] = s;
  char b[64]; snprintf(b, sizeof b, "%u,%u,%u", port, last[port][0], last[port][1]); Engine::self->ev.emit("rumble", b); return true; }

static retro_time_t RETRO_CALLCONV perfUsec() { return nowNs() / 1000; }
static uint64_t RETRO_CALLCONV cpuFeatures() {
#if defined(__aarch64__)
  return RETRO_SIMD_NEON | RETRO_SIMD_ASIMD | RETRO_SIMD_VFPV3 | RETRO_SIMD_VFPV4;
#else
  return RETRO_SIMD_SSE | RETRO_SIMD_SSE2;
#endif
}
static retro_perf_tick_t RETRO_CALLCONV perfCounter() { return (retro_perf_tick_t)nowNs(); }
static void RETRO_CALLCONV perfNop(struct retro_perf_counter*) {} static void RETRO_CALLCONV perfLogNop() {}

// A core brings its texts in English and, for some languages, a second list with the words it has in them. Keys and values always come from the first.
static const char* word(std::initializer_list<const char*> l) { for (auto s : l) if (s && *s) return s; return ""; }
template <class D> static const D& twin(const D* l, const char* key) { static const D none{}; for (; l && l->key; l++) if (!strcmp(l->key, key)) return *l; return none; }
template <class D, class V> static void readValues(const V* vals, const V* words, D& o) {
  for (int i = 0; i < RETRO_NUM_CORE_OPTION_VALUES_MAX && vals[i].value; i++) { const char* w = nullptr; for (int k = 0; k < RETRO_NUM_CORE_OPTION_VALUES_MAX && words[k].value; k++) if (!strcmp(words[k].value, vals[i].value)) { w = words[k].label; break; } o.values.push_back({vals[i].value, word({w, vals[i].label, vals[i].value})}); } }

bool Engine::env(unsigned cmd, void* data) {
  switch (cmd) {
  case RETRO_ENVIRONMENT_GET_CAN_DUPE: *(bool*)data = true; return true;
  case RETRO_ENVIRONMENT_GET_OVERSCAN: *(bool*)data = false; return true;
  case RETRO_ENVIRONMENT_SET_ROTATION: lastRot = *(const unsigned*)data & 3; if (video) video->layout.rotation = lastRot; return true;
  case RETRO_ENVIRONMENT_SET_MESSAGE: ev.emit("msg", S(((retro_message*)data)->msg)); return true;
  case RETRO_ENVIRONMENT_GET_MESSAGE_INTERFACE_VERSION: *(unsigned*)data = 1; return true;
  case RETRO_ENVIRONMENT_SET_MESSAGE_EXT: { auto m = (const retro_message_ext*)data; nbLog("core message: %s", S(m->msg)); if (m->target != RETRO_MESSAGE_TARGET_LOG && m->type != RETRO_MESSAGE_TYPE_STATUS && m->type != RETRO_MESSAGE_TYPE_PROGRESS) ev.emit("msg", S(m->msg)); return true; }
  case RETRO_ENVIRONMENT_SHUTDOWN: stop_ = true; return true;
  case RETRO_ENVIRONMENT_SET_PERFORMANCE_LEVEL: case RETRO_ENVIRONMENT_SET_INPUT_DESCRIPTORS: case RETRO_ENVIRONMENT_SET_CONTROLLER_INFO:
  case RETRO_ENVIRONMENT_SET_MEMORY_MAPS: case RETRO_ENVIRONMENT_SET_SUPPORT_NO_GAME: case RETRO_ENVIRONMENT_SET_SUPPORT_ACHIEVEMENTS:
  case RETRO_ENVIRONMENT_SET_SERIALIZATION_QUIRKS: case RETRO_ENVIRONMENT_SET_SUBSYSTEM_INFO: return true;
  case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY: case RETRO_ENVIRONMENT_GET_CORE_ASSETS_DIRECTORY: *(const char**)data = cfg.systemDir.c_str(); return true;
  case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY: *(const char**)data = cfg.saveDir.c_str(); return true;
  case RETRO_ENVIRONMENT_GET_LIBRETRO_PATH: *(const char**)data = cfg.core.c_str(); return true;
  case RETRO_ENVIRONMENT_GET_USERNAME: *(const char**)data = "Player"; return true;
  case RETRO_ENVIRONMENT_GET_LANGUAGE: *(unsigned*)data = cfg.language; return true;
  case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT: { auto f = *(const retro_pixel_format*)data; if (f > RETRO_PIXEL_FORMAT_RGB565) return false; fmt_ = f; return true; }
  case RETRO_ENVIRONMENT_GET_LOG_INTERFACE: ((retro_log_callback*)data)->log = coreLog; return true;
  case RETRO_ENVIRONMENT_GET_PERF_INTERFACE: { auto p = (retro_perf_callback*)data; p->get_time_usec = perfUsec; p->get_cpu_features = cpuFeatures; p->get_perf_counter = perfCounter; p->perf_register = perfNop; p->perf_start = perfNop; p->perf_stop = perfNop; p->perf_log = perfLogNop; return true; }
  case RETRO_ENVIRONMENT_GET_RUMBLE_INTERFACE: ((retro_rumble_interface*)data)->set_rumble_state = rumble; return true;
  case RETRO_ENVIRONMENT_GET_INPUT_BITMASKS: return true;
  case RETRO_ENVIRONMENT_GET_INPUT_MAX_USERS: *(unsigned*)data = 4; return true;
  case RETRO_ENVIRONMENT_GET_INPUT_DEVICE_CAPABILITIES: *(uint64_t*)data = (1ull << RETRO_DEVICE_JOYPAD) | (1ull << RETRO_DEVICE_ANALOG) | (1ull << RETRO_DEVICE_POINTER) | (1ull << RETRO_DEVICE_MOUSE) | (1ull << RETRO_DEVICE_LIGHTGUN); return true;
  case RETRO_ENVIRONMENT_GET_AUDIO_VIDEO_ENABLE: if (data) *(int*)data = (drawThis_ ? 1 : 0) | 2; return true;
  case RETRO_ENVIRONMENT_GET_FASTFORWARDING: *(bool*)data = fast_ > 1 || coreFast_; return true;
  case RETRO_ENVIRONMENT_SET_FASTFORWARDING_OVERRIDE: if (data) coreFast_ = ((retro_fastforwarding_override*)data)->fastforward; return true;
  case RETRO_ENVIRONMENT_GET_TARGET_REFRESH_RATE: *(float*)data = 60.f; return true;
  case RETRO_ENVIRONMENT_GET_JIT_CAPABLE: *(bool*)data = true; return true;
  case RETRO_ENVIRONMENT_GET_SAVESTATE_CONTEXT: *(int*)data = RETRO_SAVESTATE_CONTEXT_NORMAL; return true;
  case RETRO_ENVIRONMENT_SET_FRAME_TIME_CALLBACK: ft_ = *(retro_frame_time_callback*)data; return true;
  case RETRO_ENVIRONMENT_SET_AUDIO_BUFFER_STATUS_CALLBACK: if (data) abs_ = *(retro_audio_buffer_status_callback*)data; else abs_ = {}; return true;
  case RETRO_ENVIRONMENT_SET_MINIMUM_AUDIO_LATENCY: return true;
  // options
  case RETRO_ENVIRONMENT_GET_CORE_OPTIONS_VERSION: *(unsigned*)data = 2; return true;
  case RETRO_ENVIRONMENT_SET_VARIABLES: for (auto v = (const retro_variable*)data; v->key; v++) { Opt o; std::string t = S(v->value); auto p = t.find("; "); if (p == std::string::npos) continue; o.desc = t.substr(0, p); t = t.substr(p + 2);
      size_t i = 0; while (i <= t.size()) { size_t j = t.find('|', i); if (j == std::string::npos) j = t.size(); auto x = t.substr(i, j - i); o.values.push_back({x, x}); i = j + 1; } addOption(v->key, o); } return true;
  case RETRO_ENVIRONMENT_SET_CORE_OPTIONS: case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_INTL: { retro_core_options_intl i{(retro_core_option_definition*)data, nullptr}; if (cmd == RETRO_ENVIRONMENT_SET_CORE_OPTIONS_INTL) i = *(retro_core_options_intl*)data;
    for (auto d = i.us; d && d->key; d++) { auto& t = twin(i.local, d->key); Opt o; o.desc = word({t.desc, d->desc}); o.info = word({t.info, d->info}); o.def = S(d->default_value); readValues(d->values, t.values, o); addOption(d->key, o); } return true; }
  case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_V2: case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_V2_INTL: { retro_core_options_v2_intl i{(retro_core_options_v2*)data, nullptr}; if (cmd == RETRO_ENVIRONMENT_SET_CORE_OPTIONS_V2_INTL) i = *(retro_core_options_v2_intl*)data; if (!i.us) return false; retro_core_options_v2 l{}; if (i.local) l = *i.local;
    for (auto c = i.us->categories; c && c->key; c++) { auto& t = twin(l.categories, c->key); cats_[c->key] = {word({t.desc, c->desc}), word({t.info, c->info})}; }
    for (auto d = i.us->definitions; d && d->key; d++) { auto& t = twin(l.definitions, d->key); Opt o; o.desc = word({t.desc_categorized, t.desc, d->desc_categorized, d->desc}); o.info = word({t.info_categorized, t.info, d->info_categorized, d->info}); o.cat = S(d->category_key); o.def = S(d->default_value); readValues(d->values, t.values, o); addOption(d->key, o); } return true; }
  case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_DISPLAY: case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_UPDATE_DISPLAY_CALLBACK: return true;
  case RETRO_ENVIRONMENT_GET_VARIABLE: { auto v = (retro_variable*)data; auto it = opts_.find(S(v->key)); if (it == opts_.end()) { auto c = cfg.options.find(S(v->key)); if (c == cfg.options.end()) { v->value = nullptr; return false; } v->value = c->second.c_str(); return true; } v->value = it->second.value.c_str(); return true; }
  case RETRO_ENVIRONMENT_SET_VARIABLE: { auto v = (const retro_variable*)data; if (!v) return true; auto it = opts_.find(S(v->key)); if (it == opts_.end()) return false; for (auto& x : it->second.values) if (x.first == S(v->value)) { it->second.value = x.first; optsDirty_ = true; return true; } return false; }
  case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE: *(bool*)data = optsDirty_; optsDirty_ = false; return true;
  // disks
  case RETRO_ENVIRONMENT_GET_DISK_CONTROL_INTERFACE_VERSION: *(unsigned*)data = 1; return true;
  case RETRO_ENVIRONMENT_SET_DISK_CONTROL_INTERFACE: { disk_ = {}; if (data) memcpy(&disk_, data, sizeof(retro_disk_control_callback)); diskSet_ = data; return true; }
  case RETRO_ENVIRONMENT_SET_DISK_CONTROL_EXT_INTERFACE: { disk_ = {}; if (data) disk_ = *(retro_disk_control_ext_callback*)data; diskSet_ = data; return true; }
  // video
  case RETRO_ENVIRONMENT_GET_PREFERRED_HW_RENDER: *(unsigned*)data = cfg.vulkan ? RETRO_HW_CONTEXT_VULKAN : RETRO_HW_CONTEXT_OPENGLES3; return true;
  case RETRO_ENVIRONMENT_SET_HW_RENDER: { auto h = (retro_hw_render_callback*)data; auto t = h->context_type;
    if (t == RETRO_HW_CONTEXT_NONE) { hwSet_ = false; hw_ = {}; return true; }
    bool gles = t == RETRO_HW_CONTEXT_OPENGLES2 || t == RETRO_HW_CONTEXT_OPENGLES3 || t == RETRO_HW_CONTEXT_OPENGLES_VERSION; bool vk = t == RETRO_HW_CONTEXT_VULKAN;
    if (!gles && !(vk && cfg.vulkan)) { nbLog("refused hw context type %d", (int)t); return false; }
    if (loaded_) { nbLog("hw context change while running is not supported"); return false; }
    h->get_current_framebuffer = glCurrentFbo; h->get_proc_address = glProc; hw_ = *h; hwSet_ = true; return true; }
  case RETRO_ENVIRONMENT_SET_HW_SHARED_CONTEXT: return true;
  case RETRO_ENVIRONMENT_GET_HW_RENDER_INTERFACE: { auto p = video ? video->hwInterface() : nullptr; if (!p) return false; *(const void**)data = p; return true; }
  case RETRO_ENVIRONMENT_SET_HW_RENDER_CONTEXT_NEGOTIATION_INTERFACE: neg_ = (const retro_hw_render_context_negotiation_interface*)data; return true;
  case RETRO_ENVIRONMENT_GET_HW_RENDER_CONTEXT_NEGOTIATION_INTERFACE_SUPPORT: { auto i = (retro_hw_render_context_negotiation_interface*)data; if (i->interface_type != RETRO_HW_RENDER_CONTEXT_NEGOTIATION_INTERFACE_VULKAN) return false; i->interface_version = 2; return true; }
  case RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO: { auto a = (const retro_system_av_info*)data; bool t = a->timing.fps != av_.timing.fps || a->timing.sample_rate != av_.timing.sample_rate; av_ = *a; applyGeometry(av_.geometry); if (t) needReinit_ = true; return true; }
  case RETRO_ENVIRONMENT_SET_GEOMETRY: { auto g = (const retro_game_geometry*)data; av_.geometry.base_width = g->base_width; av_.geometry.base_height = g->base_height; av_.geometry.aspect_ratio = g->aspect_ratio; applyGeometry(av_.geometry); return true; }
  default: return false; }
}

void Engine::applyGeometry(const retro_game_geometry& g) { if (!video) return; auto& l = video->layout; float a = g.aspect_ratio; if (a <= 0) a = g.base_height ? (float)g.base_width / g.base_height : 4.f / 3; if (l.gameAspect != a) ev.emit("aspect", std::to_string(a)); l.gameAspect = a; l.baseW = g.base_width; l.baseH = g.base_height; }

void Engine::videoRefresh(const void* d, unsigned w, unsigned h, size_t pitch) { auto e = self; e->gotFrame_ = true; { static unsigned pw, ph; if (d && (w != pw || h != ph)) { pw = w; ph = h; nbLog("picture %ux%u", w, h); } } if (!e->video || !e->loaded_) return;
  if (!d) { e->video->present(nullptr, false, w, h, false); return; }
  if (d == RETRO_HW_FRAME_BUFFER_VALID) { e->video->present(nullptr, true, w, h, e->drawThis_); return; }
  SoftFrame f{d, w, h, pitch, e->fmt_}; e->video->present(&f, false, w, h, e->drawThis_); }
void Engine::audioSample(int16_t l, int16_t r) { int16_t s[2] = {l, r}; self->audio_.push(s, 1); }
size_t Engine::audioBatch(const int16_t* d, size_t n) { self->audio_.push(d, n); return n; }
// A press shorter than one frame still reaches the game: hits are latched until polled.
void Engine::inputPoll() { for (int p = 0; p < 8; p++) self->btnL_[p] = self->btn_[p] | self->btnHit_[p].exchange(0); }
int16_t Engine::inputState(unsigned port, unsigned dev, unsigned idx, unsigned id) { auto e = self; if (port >= 8) return 0;
  switch (dev & RETRO_DEVICE_MASK) {
  case RETRO_DEVICE_JOYPAD: if (id == RETRO_DEVICE_ID_JOYPAD_MASK) return (int16_t)e->btnL_[port]; return id < 16 ? (e->btnL_[port] >> id) & 1 : 0;
  case RETRO_DEVICE_ANALOG: if (idx <= RETRO_DEVICE_INDEX_ANALOG_RIGHT && id < 2) return e->ax_[port][idx][id];
    if (idx == RETRO_DEVICE_INDEX_ANALOG_BUTTON && id < 16) { if (id == RETRO_DEVICE_ID_JOYPAD_L2 || id == RETRO_DEVICE_ID_JOYPAD_R2) { int16_t v = e->ax_[port][2][id == RETRO_DEVICE_ID_JOYPAD_R2]; if (v > 0) return v; } return (e->btnL_[port] >> id) & 1 ? 32767 : 0; } return 0;
  case RETRO_DEVICE_POINTER: case RETRO_DEVICE_LIGHTGUN: { if (port || !e->video) return 0; Rect r = e->video->layout.fit(e->winW_, e->winH_); float x = (e->px_ - r.x0) / std::max(1.f, r.x1 - r.x0), y = (e->py_ - r.y0) / std::max(1.f, r.y1 - r.y0); bool in = x >= 0 && x <= 1 && y >= 0 && y <= 1;
    int16_t X = (int16_t)std::clamp((x * 2 - 1) * 32767.f, -32767.f, 32767.f), Y = (int16_t)std::clamp((y * 2 - 1) * 32767.f, -32767.f, 32767.f);
    if ((dev & RETRO_DEVICE_MASK) == RETRO_DEVICE_POINTER) { if (idx) return 0; if (id == RETRO_DEVICE_ID_POINTER_X) return X; if (id == RETRO_DEVICE_ID_POINTER_Y) return Y; if (id == RETRO_DEVICE_ID_POINTER_PRESSED) return e->pd_ && in; if (id == RETRO_DEVICE_ID_POINTER_COUNT) return e->pd_ && in; return 0; }
    if (id == RETRO_DEVICE_ID_LIGHTGUN_SCREEN_X) return X; if (id == RETRO_DEVICE_ID_LIGHTGUN_SCREEN_Y) return Y; if (id == RETRO_DEVICE_ID_LIGHTGUN_TRIGGER) return e->pd_; if (id == RETRO_DEVICE_ID_LIGHTGUN_IS_OFFSCREEN) return !in; return 0; }
  } return 0; }

// ---- files ----
static bool readFile(const std::string& p, std::string& o) { FILE* f = fopen(p.c_str(), "rb"); if (!f) return false; fseek(f, 0, SEEK_END); long n = ftell(f); fseek(f, 0, SEEK_SET); if (n < 0) { fclose(f); return false; } o.resize(n); bool ok = n == 0 || fread(&o[0], 1, n, f) == (size_t)n; fclose(f); return ok; }
static bool writeFileAtomic(const std::string& p, const void* d, size_t n) { std::string t = p + ".tmp"; FILE* f = fopen(t.c_str(), "wb"); if (!f) return false; bool ok = fwrite(d, 1, n, f) == n; ok = fflush(f) == 0 && ok; ok = fclose(f) == 0 && ok; if (!ok) { remove(t.c_str()); return false; } return rename(t.c_str(), p.c_str()) == 0; }
static uint32_t fnv(const void* d, size_t n) { uint32_t h = 2166136261u; auto p = (const uint8_t*)d; for (size_t i = 0; i < n; i++) h = (h ^ p[i]) * 16777619u; return h; }

void Engine::saveSram() { if (!loaded_ || cfg.sramFile.empty()) return; size_t n = c_->retro_get_memory_size(RETRO_MEMORY_SAVE_RAM); void* d = c_->retro_get_memory_data(RETRO_MEMORY_SAVE_RAM); if (!n || !d) return; uint32_t h = fnv(d, n); if (h == sramHash_) return; if (writeFileAtomic(cfg.sramFile, d, n)) sramHash_ = h; else ev.emit("error", "save"); }
/** When the person leaves. Not in the first two seconds: then the last session's state may still be waiting to be loaded, and would be replaced by an empty one. */
void Engine::autoSave(const std::string& f) { if (loaded_ && !f.empty() && frames > 120) saveState(f); }
bool Engine::saveState(const std::string& f) { size_t n = c_->retro_serialize_size(); if (!n) return false; std::vector<uint8_t> b(n); if (!c_->retro_serialize(b.data(), n)) return false; return writeFileAtomic(f, b.data(), n); }
bool Engine::loadState(const std::string& f) { std::string b; if (!readFile(f, b) || b.empty()) return false; rw_.clear(); rwBytes_ = 0; return c_->retro_unserialize(b.data(), b.size()); }
void Engine::reset() { c_->retro_reset(); rw_.clear(); rwBytes_ = 0; }
std::string Engine::discJson() { if (!diskSet_ || !disk_.get_num_images) return "[]"; unsigned n = disk_.get_num_images(), cur = disk_.get_image_index(); std::string s = "["; for (unsigned i = 0; i < n && i < 16; i++) { char l[256] = ""; if (!disk_.get_image_label || !disk_.get_image_label(i, l, sizeof l) || !*l) snprintf(l, sizeof l, "%u", i + 1); s += (i ? "," : "") + std::string("{\"n\":\"") + jsonEsc(l) + "\",\"on\":" + (i == cur ? "true}" : "false}"); } return s + "]"; }
bool Engine::changeDisc(int i) { if (!diskSet_ || i < 0 || (unsigned)i >= disk_.get_num_images()) return false; bool ok = disk_.set_eject_state(true); for (int k = 0; k < 30 && ok; k++) c_->retro_run(); ok = ok && disk_.set_image_index(i); disk_.set_eject_state(false); return ok; }

void Engine::rewindPush() { size_t n = c_->retro_serialize_size(); if (!n || n > 6u << 20) return; std::vector<uint8_t> b(n); if (!c_->retro_serialize(b.data(), n)) return; rwBytes_ += n; rw_.push_back(std::move(b)); while (rwBytes_ > (size_t)cfg.rewind << 20 && rw_.size() > 1) { rwBytes_ -= rw_.front().size(); rw_.pop_front(); } }
bool Engine::rewindPop() { if (rw_.empty()) return false; auto& b = rw_.back(); c_->retro_unserialize(b.data(), b.size()); if (rw_.size() > 1) { rwBytes_ -= b.size(); rw_.pop_back(); } return true; }

// ---- lifecycle ----
bool Engine::load(std::string& err) {
  if (!c_->open(cfg.core, err)) return false;
  c_->retro_set_environment(environment); c_->retro_init(); c_->retro_set_video_refresh(videoRefresh); c_->retro_set_audio_sample(audioSample); c_->retro_set_audio_sample_batch(audioBatch); c_->retro_set_input_poll(inputPoll); c_->retro_set_input_state(inputState);
  retro_system_info si{}; c_->retro_get_system_info(&si); nbLog("core %s %s, rom %s", S(si.library_name), S(si.library_version), cfg.rom.c_str());
  retro_game_info gi{}; gi.path = cfg.rom.c_str(); if (!si.need_fullpath) { if (!readFile(cfg.rom, romData_)) { err = "read"; return false; } gi.data = romData_.data(); gi.size = romData_.size(); }
  if (!c_->retro_load_game(&gi)) { err = "rejected"; return false; }
  c_->retro_get_system_av_info(&av_); if (av_.timing.fps < 10 || av_.timing.fps > 300) av_.timing.fps = 60; if (av_.timing.sample_rate < 4000) av_.timing.sample_rate = 48000;
  nbLog("av %ux%u max %ux%u fps %.3f rate %.0f hw %d", av_.geometry.base_width, av_.geometry.base_height, av_.geometry.max_width, av_.geometry.max_height, av_.timing.fps, av_.timing.sample_rate, hwSet_ ? (int)hw_.context_type : -1);
  targetFps = av_.timing.fps; bool vk = hwSet_ && hw_.context_type == RETRO_HW_CONTEXT_VULKAN;
  video = vk ? makeVkVideo(neg_) : makeGlVideo(); video->filter = cfg.filter; video->layout.aspect = cfg.aspect; video->layout.portraitTop = cfg.portraitTop; video->layout.rotation = lastRot;
  if (!video->init(cfg, err)) return false; applyGeometry(av_.geometry);
  return true; }

void Engine::run() {
  std::string err; alive_ = true;
  if (!load(err)) { nbLog("load failed: %s", err.c_str()); ev.emit("error", err); drain(); alive_ = false; return; }
  ev.emit("window", "");                     // ask the app to hand over its surface now
  bool attached = false;
  while (!stop_) { drain(); if (winW_ > 0) break; std::this_thread::sleep_for(std::chrono::milliseconds(4)); }     // a screen that went off brings it when it is back on
  if (!stop_ && hwSet_) { attached = video->attachCore(&hw_, av_.geometry.max_width, av_.geometry.max_height, err); if (!attached) { nbLog("attach failed: %s", err.c_str()); ev.emit("error", err.empty() ? "gpu" : err); stop_ = true; } }
  if (!stop_) {
    loaded_ = true;
    for (auto& d : cfg.devices) c_->retro_set_controller_port_device(d.first, d.second);
    if (!cfg.sramFile.empty()) { std::string s; size_t n = c_->retro_get_memory_size(RETRO_MEMORY_SAVE_RAM); void* d = c_->retro_get_memory_data(RETRO_MEMORY_SAVE_RAM); if (n && d) { if (readFile(cfg.sramFile, s) && !s.empty()) memcpy(d, s.data(), std::min(n, s.size())); sramHash_ = fnv(d, n); } }
    ev.emit("gpu", video->gpuName); ev.emit("options", optionsJson());
    loop();
  }
  audio_.stop(); perfEnd(); saveSram(); autoSave(cfg.autoState);
  drain(); ev.emit("closing", "");
  c_->retro_unload_game(); loaded_ = false; if (attached) video->detachCore(); c_->retro_deinit(); drain(); alive_ = false; drain();
  delete video; video = nullptr; if (gLog) { fclose(gLog); gLog = nullptr; }
}

void Engine::loop() {
  perfBegin(cfg.cpuPin, av_.timing.fps); nbLog("%s", perfDescribe().c_str()); targetFps = av_.timing.fps;
  if (cfg.audio) audio_.start(av_.timing.sample_rate, cfg.audioLatencyMs, cfg.volume);
  bool triedAuto = cfg.autoState.empty() || cfg.autoState[0] != '/'; int n = 0; int64_t next = nowNs(), lastSram = next, lastSt = next; int stFrames = 0, slow = 0, weak = 0; double busy = 0, gpu = 0; int64_t lastEnd = next;
  while (!stop_) {
    drain(); if (stop_) break;
    if (paused_) { std::this_thread::sleep_for(std::chrono::milliseconds(8)); next = nowNs(); lastSt = lastEnd = next; stFrames = slow = 0; busy = gpu = 0; continue; }
    if (needReinit_) { needReinit_ = false; targetFps = av_.timing.fps; perfTarget(av_.timing.fps); if (cfg.audio) { audio_.stop(); audio_.start(av_.timing.sample_rate, cfg.audioLatencyMs, cfg.volume); } }
    int ff = rewinding_ ? 1 : std::max((int)fast_, coreFast_ ? 4 : 1); int64_t period = (int64_t)(1e9 / av_.timing.fps / ff); int64_t t = nowNs();
    if (!triedAuto && n == 3) { triedAuto = true; struct stat st; std::string mark = cfg.autoState + ".resume"; if (!stat(mark.c_str(), &st)) { remove(mark.c_str()); if (loadState(cfg.autoState)) ev.emit("resumed", ""); } }
    // Skip drawing (never emulation) while fast-forwarding.
    drawThis_ = ff <= 1 || n % ff == 0; audio_.mute = rewinding_ || ff > 1;
    if (ft_.callback) ft_.callback(ff > 1 ? ft_.reference : (retro_usec_t)(1e6 / av_.timing.fps));
    if (abs_.callback) { double f = audio_.fill(); abs_.callback(cfg.audio, (unsigned)(f * 100), f < 0.12); }
    if (cfg.rewind > 0) { if (rewinding_) { if (n % 2 == 0) rewindPop(); } else if (n % 4 == 0) rewindPush(); }
    video->shownNs = video->gpuNs = 0; video->beginFrame(); gotFrame_ = false; c_->retro_run(); if (!gotFrame_) video->present(nullptr, false, 0, 0, false);
    n++; frames = n; int64_t e = nowNs(), work = std::max<int64_t>(0, e - t - video->shownNs); if (ff == 1) perfFrame(work); busy += (double)work; gpu += (double)video->gpuNs; if (e - lastEnd > period * 3 / 2) slow++; lastEnd = e; stFrames++;
    if (e - lastSt >= 1000000000ll) { char b[96]; double s = (e - lastSt) / 1e9; snprintf(b, sizeof b, "%.1f,%.2f,%.0f,%.0f,%.0f", stFrames / s, av_.timing.fps, 100.0 * busy / (double)(e - lastSt), 100.0 * gpu / (double)(e - lastSt), 100.0 * slow / stFrames); ev.emit("stats", b);
      if (perfPinned() && ff == 1) { weak = stFrames / s < av_.timing.fps * 0.93 ? weak + 1 : 0; if (weak >= 8) { perfUnpin(); nbLog("%s", perfDescribe().c_str()); } }
      lastSt = e; stFrames = slow = 0; busy = gpu = 0; }
    if (e - lastSram > 10000000000ll) { lastSram = e; saveSram(); }
    next += period; if (next < e - period * 3) next = e;     // too far behind: do not sprint to catch up
    if (next > e) std::this_thread::sleep_until(Clock::time_point(std::chrono::nanoseconds(next)));
  }
}
