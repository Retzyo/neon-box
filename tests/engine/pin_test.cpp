// The threads the Switch engine waits for go to the fast cores, found by the names it gives them, and go back there when Android moved them; all others stay where Android puts them.
#include <atomic>
#include <cstdio>
#include <pthread.h>
#include <sched.h>
#include <thread>
#include <vector>
#include "common.h"
void nbLog(const char*, ...) {}
int main() {
  const char* names[] = {"CPUCore_0", "CPUThread", "VulkanWorker", "VkPipelineBuild", "GPU", "AudioRenderer", "GPUother", "HostTiming"}; const bool hot[] = {1, 1, 1, 1, 0, 0, 0, 0}; const int n = 8;
  std::atomic<int> up{0}; std::atomic<bool> go{true}; std::vector<std::thread> t; int bad = 0; cpu_set_t all; sched_getaffinity(0, sizeof all, &all); int total = CPU_COUNT(&all);
  if (total < 2) { puts("needs two processors"); return 1; }
  for (int i = 0; i < n; i++) t.emplace_back([&, i] { pthread_setname_np(pthread_self(), names[i]); up++; while (go) std::this_thread::sleep_for(std::chrono::milliseconds(2)); });
  while (up < n) std::this_thread::yield();
  int first = 0; while (!CPU_ISSET(first, &all)) first++;
  auto look = [&](const char* when) { for (int i = 0; i < n; i++) { cpu_set_t s; pthread_getaffinity_np(t[i].native_handle(), sizeof s, &s); bool moved = CPU_COUNT(&s) == 1 && CPU_ISSET(first, &s); if (moved != hot[i]) { printf("BAD %s: %s\n", when, names[i]); bad++; } } };
  if (pinHot({}) != 0) { puts("BAD no fast cores, nothing to do"); bad++; }
  int a = pinHot({first}), b = pinHot({first}); look("at the start"); if (a != 4 || b != 4) { printf("BAD count %d %d\n", a, b); bad++; }
  // what an older kernel does when the app leaves the screen and comes back: every thread may run anywhere again
  for (auto& x : t) pthread_setaffinity_np(x.native_handle(), sizeof all, &all);
  a = pinHot({first}); look("after a visit to another app"); if (a != 4) { printf("BAD count after %d\n", a); bad++; }
  // a core this process may not use at the moment: nothing is there, and nothing is broken by trying
  if (pinHot({CPU_SETSIZE - 1}) != 0) { puts("BAD counted a core that is not there"); bad++; } look("after a refusal");
  go = false; for (auto& x : t) x.join(); puts(bad ? "pin bad" : "pin good"); return bad; }
