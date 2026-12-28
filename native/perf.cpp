// Lets Android place the emulation thread and tells it how much time each frame may take (ADPF).
// Choosing the cores by hand is experimental: off unless the player asks for it, checked, and undone when it does not help.
#include <algorithm>
#include <cerrno>
#include <sched.h>
#include <dirent.h>
#include <unistd.h>
#include <sys/resource.h>
#include "common.h"
#ifdef __ANDROID__
#include <android/performance_hint.h>
static APerformanceHintSession* gHint = nullptr;
#endif
static cpu_set_t gBefore; static bool gPinned = false; static std::string gHow = "cores: left to Android";
static std::vector<std::pair<long, int>> cpus() {
  std::vector<std::pair<long, int>> v; long n = std::clamp<long>(sysconf(_SC_NPROCESSORS_CONF), 1, CPU_SETSIZE);
  for (int i = 0; i < n; i++) { char p[96]; snprintf(p, sizeof p, "/sys/devices/system/cpu/cpu%d/cpufreq/cpuinfo_max_freq", i); FILE* f = fopen(p, "r"); long k = 0; if (f) { if (fscanf(f, "%ld", &k) != 1) k = 0; fclose(f); } if (k > 0) v.push_back({k, i}); }
  return v; }
// Every core except the slowest group. Works for two, three or four groups, without a fixed percentage.
std::vector<int> fastCores(const std::vector<std::pair<long, int>>& v) { std::vector<int> r; if (v.size() < 4) return r; long mn = v[0].first; for (auto& c : v) mn = std::min(mn, c.first); for (auto& c : v) if (c.first > mn) r.push_back(c.second); if (r.size() < 2) r.clear(); return r; }
static void pin() {
  auto f = fastCores(cpus()); if (f.empty()) { gHow = "cores: left to Android (no clear fast group)"; return; }
  if (sched_getaffinity(0, sizeof gBefore, &gBefore)) return;
  cpu_set_t s, now; CPU_ZERO(&s); CPU_ZERO(&now); for (int c : f) if (CPU_ISSET(c, &gBefore)) CPU_SET(c, &s);
  if (CPU_COUNT(&s) < 2 || sched_setaffinity(0, sizeof s, &s) || sched_getaffinity(0, sizeof now, &now) || !CPU_EQUAL(&s, &now)) { sched_setaffinity(0, sizeof gBefore, &gBefore); gHow = "cores: left to Android (choice refused)"; return; }
  gPinned = true; gHow = "cores: chosen by hand"; for (int c : f) gHow += " " + std::to_string(c); }
bool perfPinned() { return gPinned; }
/** The fast cores, or none when they are too few to hold a big engine's threads. */
std::vector<int> perfFastCores() { auto f = fastCores(cpus()); if (f.size() < 3) f.clear(); return f; }
// What the Switch engine calls the threads a game waits for: its processor cores, its Vulkan worker and the makers of shaders. "GPU" is left to Android: Eden held it there too, and took that back because a big game got slower (943f1fc760).
static bool hotThread(const std::string& n) { return n.rfind("CPUCore_", 0) == 0 || n == "CPUThread" || n == "VulkanWorker" || n.rfind("VkPipelineBuil", 0) == 0; }
/** Puts this process's hot threads on these cores. Before Linux 6.2 they forget it whenever Android moves the app to the background or back, so it is asked for again each time. Returns how many are there. */
int pinHot(const std::vector<int>& cores) {
  cpu_set_t s; CPU_ZERO(&s); for (int c : cores) CPU_SET(c, &s); int there = 0; DIR* d = cores.empty() ? nullptr : opendir("/proc/self/task"); if (!d) return 0;
  while (dirent* e = readdir(d)) { int t = atoi(e->d_name); if (t <= 0) continue; char p[64], n[32] = ""; snprintf(p, sizeof p, "/proc/self/task/%d/comm", t); if (FILE* f = fopen(p, "r")) { if (!fgets(n, sizeof n, f)) n[0] = 0; fclose(f); } n[strcspn(n, "\n")] = 0; if (hotThread(n) && !sched_setaffinity(t, sizeof s, &s)) there++; }
  closedir(d); return there; }
void perfUnpin() { if (!gPinned) return; sched_setaffinity(0, sizeof gBefore, &gBefore); gPinned = false; gHow = "cores: back to Android, the choice did not help"; }
std::string perfDescribe() { return gHow; }
void perfBegin(int pinMode, double fps) {
  setpriority(PRIO_PROCESS, 0, -10); gPinned = false; gHow = "cores: left to Android"; if (pinMode) pin();
#ifdef __ANDROID__
  if (auto m = APerformanceHint_getManager()) { int32_t tid = gettid(); gHint = APerformanceHint_createSession(m, &tid, 1, (int64_t)(1e9 / fps)); nbLog("performance hints %s", gHint ? "on" : "not offered by this phone"); }
#else
  (void)fps;
#endif
}
void perfTarget(double fps) {
#ifdef __ANDROID__
  if (gHint && fps > 0) APerformanceHint_updateTargetWorkDuration(gHint, (int64_t)(1e9 / fps));
#else
  (void)fps;
#endif
}
void perfFrame(int64_t ns) {
#ifdef __ANDROID__
  if (gHint && ns > 0) APerformanceHint_reportActualWorkDuration(gHint, ns);
#else
  (void)ns;
#endif
}
void perfEnd() {
#ifdef __ANDROID__
  if (gHint) { APerformanceHint_closeSession(gHint); gHint = nullptr; }
#endif
}
