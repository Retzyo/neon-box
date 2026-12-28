// Low-latency audio output with gentle rate matching, so sound never drifts from the picture.
#include <algorithm>
#include <cmath>
#include "common.h"
#ifdef __ANDROID__
#include <aaudio/AAudio.h>
#endif
int Audio::pull(float* out, int n) {
  uint64_t r = r_.load(std::memory_order_relaxed), w = w_.load(std::memory_order_acquire); double avail = (double)(w - r);
  if (!primed_ && avail >= target_) primed_ = true;
  double ratio = coreRate_ / deviceRate * (1.0 + 0.006 * std::clamp((avail - target_) / target_, -1.0, 1.0)); int i = 0;
  if (primed_) for (; i < n; i++) { if ((double)(w - r) < 4) { primed_ = false; break; }
    float t = (float)frac_; float g = mute ? 0.f : volume_; gain_ += (g - gain_) * 0.004f;
    for (int c = 0; c < 2; c++) { auto s = [&](uint64_t k) { return ring_[((r + k) % cap_) * 2 + c] / 32768.f; }; float a = s(0), b = s(1), d = s(2), e = s(3); // Catmull-Rom between b and d
      out[i * 2 + c] = gain_ * (b + 0.5f * t * (d - a + t * (2 * a - 5 * b + 4 * d - e + t * (3 * (b - d) + e - a)))); }
    frac_ += ratio; while (frac_ >= 1) { frac_ -= 1; r++; } }
  for (; i < n; i++) out[i * 2] = out[i * 2 + 1] = 0; r_.store(r, std::memory_order_release); return n; }
void Audio::push(const int16_t* d, size_t n) { if (!cap_ || mute) return; uint64_t w = w_.load(std::memory_order_relaxed), r = r_.load(std::memory_order_acquire); size_t room = cap_ - (size_t)(w - r); n = std::min(n, room > 8 ? room - 8 : 0); for (size_t i = 0; i < n; i++) { size_t k = (size_t)((w + i) % cap_) * 2; ring_[k] = d[i * 2]; ring_[k + 1] = d[i * 2 + 1]; } w_.store(w + n, std::memory_order_release); if (restart_.exchange(false)) open(); }
double Audio::fill() const { return cap_ ? (double)(w_ - r_) / (double)(target_ * 2) > 1 ? 1 : (double)(w_ - r_) / (double)(target_ * 2) : 0; }
#ifdef __ANDROID__
struct AudioCb { static aaudio_data_callback_result_t data(AAudioStream*, void* u, void* o, int32_t n) { ((Audio*)u)->pull((float*)o, n); return AAUDIO_CALLBACK_RESULT_CONTINUE; }
  static void error(AAudioStream*, void* u, aaudio_result_t) { ((Audio*)u)->restart_ = true; } };   // headphones plugged or unplugged
bool Audio::open() { if (stream_) { AAudioStream_close((AAudioStream*)stream_); stream_ = nullptr; } AAudioStreamBuilder* b; if (AAudio_createStreamBuilder(&b)) return false; AAudioStreamBuilder_setFormat(b, AAUDIO_FORMAT_PCM_FLOAT); AAudioStreamBuilder_setChannelCount(b, 2); AAudioStreamBuilder_setPerformanceMode(b, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY); AAudioStreamBuilder_setUsage(b, AAUDIO_USAGE_GAME); AAudioStreamBuilder_setContentType(b, AAUDIO_CONTENT_TYPE_MUSIC); AAudioStreamBuilder_setDataCallback(b, AudioCb::data, this); AAudioStreamBuilder_setErrorCallback(b, AudioCb::error, this);
  AAudioStream* s = nullptr; aaudio_result_t r = AAudioStreamBuilder_openStream(b, &s); AAudioStreamBuilder_delete(b); if (r) { nbLog("audio open: %s", AAudio_convertResultToText(r)); return false; } deviceRate = AAudioStream_getSampleRate(s); AAudioStream_setBufferSizeInFrames(s, AAudioStream_getFramesPerBurst(s) * 2); stream_ = s; AAudioStream_requestStart(s); nbLog("audio %d Hz burst %d", deviceRate, AAudioStream_getFramesPerBurst(s)); return true; }
void Audio::setPaused(bool p) { if (!stream_) return; if (p) AAudioStream_requestPause((AAudioStream*)stream_); else AAudioStream_requestStart((AAudioStream*)stream_); }
void Audio::stop() { if (stream_) { AAudioStream_requestStop((AAudioStream*)stream_); AAudioStream_close((AAudioStream*)stream_); stream_ = nullptr; } cap_ = 0; }
#else
struct AudioCb {}; bool Audio::open() { return true; } void Audio::setPaused(bool) {} void Audio::stop() { cap_ = 0; }
#endif
bool Audio::start(double rate, int ms, float vol) { coreRate_ = rate; volume_ = vol; gain_ = 0; frac_ = 0; primed_ = false; target_ = std::max<size_t>(512, (size_t)(rate * ms / 1000)); cap_ = target_ * 4 + 4096; ring_.assign(cap_ * 2, 0); w_ = r_ = 0; restart_ = false; return open(); }
