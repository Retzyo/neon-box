// A phone whose screen goes off while a game opens, and a person who leaves before the first picture: window_test ./options_core.so STATE_FILE
#include <thread>
#include "common.h"
struct NoScreen : Video { bool init(const GameConfig&, std::string&) override { return true; } void setWindow(NBWindow*, int, int) override {} bool attachCore(retro_hw_render_callback*, unsigned, unsigned, std::string&) override { return true; } void beginFrame() override {} void present(const SoftFrame*, bool, unsigned, unsigned, bool) override {} void detachCore() override {} };
uintptr_t glCurrentFbo() { return 0; } retro_proc_address_t glProc(const char*) { return nullptr; }
Video* makeGlVideo() { return new NoScreen; } Video* makeVkVideo(const retro_hw_render_context_negotiation_interface*) { return new NoScreen; }
static int bad = 0; static void yes(const char* n, bool b) { if (!b) { bad++; printf("FAIL %s\n", n); } }
static void ms(int n) { std::this_thread::sleep_for(std::chrono::milliseconds(n)); }
static int read(const char* f) { int n = -1; if (FILE* o = fopen(f, "rb")) { if (fread(&n, sizeof n, 1, o) != 1) n = -1; fclose(o); } return n; }
int main(int, char** v) { const int last = 1000000; GameConfig g; g.core = v[1]; g.audio = false; g.autoState = v[2]; auto put = [&] { FILE* o = fopen(v[2], "wb"); fwrite(&last, sizeof last, 1, o); fclose(o); };
  { put(); std::atomic<int> asked{0}, errors{0}; Engine en(g, {[&](const char* t, const std::string&) { if (!strcmp(t, "window")) asked++; if (!strcmp(t, "error")) errors++; }}); std::thread th([&] { en.run(); });
    ms(4400); yes("nothing is drawn without a window", en.frames == 0); yes("it is asked for once, and waiting is no error", asked == 1 && !errors); en.post([&] { en.autoSave(v[2]); }); ms(100); yes("nothing was played: the state of the last session stays", read(v[2]) == last);
    en.setWindow(nullptr, 4, 4); ms(600); yes("the game starts when the window comes", en.frames > 15); en.requestStop(); th.join(); yes("leaving in the first two seconds keeps the last session too", read(v[2]) == last); }
  { put(); Engine en(g, {[&](const char*, const std::string&) {}}); std::thread th([&] { en.run(); }); en.setWindow(nullptr, 4, 4); ms(2600); en.post([&] { en.autoSave(v[2]); }); ms(100); int n = read(v[2]); yes("a session that was played is saved", n > 120 && n < 400); en.requestStop(); th.join(); yes("and once more at the end", read(v[2]) >= n && read(v[2]) < 400); }
  { std::atomic<int> errors{0}; Engine en(g, {[&](const char* t, const std::string&) { if (!strcmp(t, "error")) errors++; }}); std::thread th([&] { en.run(); }); ms(200); int64_t t = nowNs(); en.requestStop(); th.join(); yes("a game whose window never came stops at once", nowNs() - t < 500000000 && !errors); }
  printf(bad ? "%d failed\n" : "window good\n", bad); return bad; }
