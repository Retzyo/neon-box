// Neon Box engine host. GPL-3.0-or-later. Made by Retsyo.
#pragma once
#include <chrono>
#include <atomic>
#include <cstdarg>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <deque>
#include <functional>
#include <map>
#include <memory>
#include <mutex>
#include <string>
#include <vector>
#include "libretro.h"

#ifdef __ANDROID__
struct ANativeWindow;
typedef ANativeWindow NBWindow;
#else
typedef void NBWindow;
#endif

void nbLog(const char* fmt, ...) __attribute__((format(printf, 1, 2)));

struct GameConfig {
  std::string core, rom, systemDir, saveDir, sramFile, autoState, optionsJson, logFile;
  std::string driverDir, driverLib, driverTmp, nativeLibDir;
  std::map<std::string, std::string> options;     // core option overrides
  std::map<unsigned, unsigned> devices;           // port -> libretro device id
  bool vulkan = false;      // which hardware API to prefer
  int filter = 0;           // 0 smooth 1 sharp 2 CRT 3 LCD
  int aspect = 0;           // 0 original 1 stretch 2 integer
  float portraitTop = -1;   // >=0: dock picture at the top in portrait (0..1)
  bool audio = true; float volume = 1.f; int audioLatencyMs = 64;
  int rewind = 0; int cpuPin = 0; bool gpuTurbo = false;
  int language = 0;
};

struct Rect { float x0, y0, x1, y1; };            // in pixels, top-left origin

// Where the game picture goes inside the window.
struct Layout {
  int aspect = 0; float portraitTop = -1; float gameAspect = 4.f / 3.f; int baseH = 240, baseW = 320; int rotation = 0;
  Rect fit(int w, int h) const;
};

struct SoftFrame { const void* data; unsigned w, h; size_t pitch; retro_pixel_format fmt; };

// A video backend owns the graphics API and draws finished frames to the window.
inline int64_t nowNs() { return std::chrono::duration_cast<std::chrono::nanoseconds>(std::chrono::steady_clock::now().time_since_epoch()).count(); }
class Video {
 public:
  virtual ~Video() = default;
  virtual bool init(const GameConfig&, std::string& err) = 0;
  virtual void setWindow(NBWindow*, int w, int h) = 0;      // null: window is gone
  virtual bool attachCore(retro_hw_render_callback* cb, unsigned maxW, unsigned maxH, std::string& err) = 0;  // hw only
  virtual void beginFrame() = 0;                            // before retro_run
  virtual void present(const SoftFrame* soft, bool hw, unsigned w, unsigned h, bool draw) = 0;
  virtual void detachCore() = 0;
  virtual const void* hwInterface() { return nullptr; }
  virtual bool capture(std::vector<uint8_t>&, int&, int&) { return false; }   // tests only
  Layout layout; int filter = 0; std::string gpuName;
  int64_t shownNs = 0, gpuNs = 0;    // this frame: time spent waiting for the screen, and for the GPU
};
Video* makeGlVideo();
Video* makeVkVideo(const retro_hw_render_context_negotiation_interface* neg);

class Audio {
 public:
  bool start(double coreRate, int latencyMs, float volume);
  void stop();
  void push(const int16_t* stereo, size_t frames);
  void setPaused(bool);
  double fill() const;       // 0..1 of the buffer
  std::atomic<bool> mute{false};
  int pull(float* out, int frames);
  int deviceRate = 48000;
 private:
  std::vector<int16_t> ring_; size_t cap_ = 0;
  std::atomic<uint64_t> w_{0}, r_{0};
  double frac_ = 0, coreRate_ = 44100; float volume_ = 1.f; float gain_ = 0.f; bool primed_ = false; size_t target_ = 2048;
  void* stream_ = nullptr; std::atomic<bool> restart_{false};
  bool open(); friend struct AudioCb;
};

// CPU placement and Android performance hints, generic for any phone.
void perfBegin(int pinMode, double fps);
void perfTarget(double fps);
void perfFrame(int64_t workNs);    // without the time spent waiting for the screen
bool perfPinned();
std::vector<int> perfFastCores();
int pinHot(const std::vector<int>& cores);
void perfUnpin();
void perfEnd();
std::string perfDescribe();

struct EngineEvents { std::function<void(const char* type, const std::string& data)> emit; };

class Engine {
 public:
  Engine(GameConfig c, EngineEvents e);
  ~Engine();
  void run();                          // blocks: load, loop, unload
  void post(std::function<void()> f);  // run on the emulation thread
  // any thread
  void setWindow(NBWindow* w, int width, int height);   // blocks until applied
  void setButton(unsigned port, unsigned id, bool down);
  void setAxis(unsigned port, unsigned stick, float x, float y);
  void setPointer(float x, float y, bool down);         // window pixels
  void setPaused(bool p); void setFast(int mult) { fast_ = mult; } void setRewinding(bool r) { rewinding_ = r; }
  void requestStop() { stop_ = true; paused_ = false; }
  // emulation thread
  bool saveState(const std::string& f); void autoSave(const std::string& f); bool loadState(const std::string& f);
  bool changeDisc(int index); std::string discJson(); std::string optionsJson(); void setOption(const std::string& k, const std::string& v);
  void reset(); void saveSram();
  GameConfig cfg; EngineEvents ev; Video* video = nullptr;
  std::atomic<int> frames{0}; std::atomic<double> targetFps{60};
  static Engine* self;
 private:
  struct Opt { std::string desc, info, cat; std::vector<std::pair<std::string, std::string>> values; std::string def, value; };
  struct Core;
  bool load(std::string& err); void drain(); void loop(); void unload();
  static bool environment(unsigned cmd, void* data);
  static void videoRefresh(const void*, unsigned, unsigned, size_t);
  static void audioSample(int16_t, int16_t); static size_t audioBatch(const int16_t*, size_t);
  static void inputPoll(); static int16_t inputState(unsigned, unsigned, unsigned, unsigned);
  bool env(unsigned cmd, void* data);
  void applyGeometry(const retro_game_geometry&); void addOption(const char* key, Opt o);
  void rewindPush(); bool rewindPop();
  std::unique_ptr<Core> c_; std::map<std::string, Opt> opts_; std::vector<std::string> optOrder_; bool optsDirty_ = false;
  std::map<std::string, std::pair<std::string,std::string>> cats_;
  retro_pixel_format fmt_ = RETRO_PIXEL_FORMAT_0RGB1555; retro_system_av_info av_{};
  retro_hw_render_callback hw_{}; bool hwSet_ = false; const retro_hw_render_context_negotiation_interface* neg_ = nullptr;
  retro_disk_control_ext_callback disk_{}; bool diskSet_ = false; retro_frame_time_callback ft_{}; retro_audio_buffer_status_callback abs_{};
  bool needReinit_ = false; std::string romData_, osk_;
  Audio audio_; bool drawThis_ = true, gotFrame_ = false; bool coreFast_ = false;
  std::atomic<uint32_t> btn_[8]{}; std::atomic<int16_t> ax_[8][3][2]{}; std::atomic<float> px_{0}, py_{0}; std::atomic<bool> pd_{false};
  uint32_t btnL_[8]{}; std::atomic<uint32_t> btnHit_[8]{};
  std::atomic<bool> stop_{false}, paused_{false}, rewinding_{false}; std::atomic<int> fast_{1};
  std::mutex qm_; std::deque<std::function<void()>> q_; int winW_ = 0, winH_ = 0; bool loaded_ = false; std::atomic<bool> alive_{false};
  std::deque<std::vector<uint8_t>> rw_; size_t rwBytes_ = 0; uint32_t sramHash_ = 0;
};
std::string jsonEsc(const std::string&);
