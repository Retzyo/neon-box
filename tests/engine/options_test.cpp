// What the game menu gets to show from an engine's options, in English and in Italian: options_test ./options_core.so
#include <thread>
#include "common.h"
struct NoScreen : Video { bool init(const GameConfig&, std::string&) override { return true; } void setWindow(NBWindow*, int, int) override {} bool attachCore(retro_hw_render_callback*, unsigned, unsigned, std::string&) override { return true; } void beginFrame() override {} void present(const SoftFrame*, bool, unsigned, unsigned, bool) override {} void detachCore() override {} };
uintptr_t glCurrentFbo() { return 0; } retro_proc_address_t glProc(const char*) { return nullptr; }
Video* makeGlVideo() { return new NoScreen; } Video* makeVkVideo(const retro_hw_render_context_negotiation_interface*) { return new NoScreen; }
static std::string options(const char* core, int language) { GameConfig g; g.core = core; g.language = language; g.audio = false; std::string out; Engine* E = nullptr;
  Engine en(g, {[&](const char* t, const std::string& d) { if (!strcmp(t, "options")) { out = d; E->requestStop(); } if (!strcmp(t, "error")) out = "error " + d; }}); E = &en; std::thread th([&] { en.run(); }); en.setWindow(nullptr, 4, 4); th.join(); return out; }
int main(int c, char** v) { int bad = 0; auto eq = [&](const char* n, const std::string& a, const std::string& b) { if (a != b) { bad++; printf("FAIL %s\n  got  %s\n  want %s\n", n, a.c_str(), b.c_str()); } };
  eq("English", options(v[1], RETRO_LANGUAGE_ENGLISH), R"([{"k":"t_region","n":"Region","i":"Where it was sold","c":"System","d":"auto","v":"auto","o":[["auto","Automatic"],["50","50 Hz"]]},{"k":"t_filter","n":"Filter","i":"Softer picture","c":"Picture","d":"off","v":"off","o":[["off","Off"],["on","On"]]},{"k":"o_speed","n":"Speed","i":"How fast","c":"","d":"1","v":"1","o":[["1","Normal"],["2","Double"]]}])");
  // what has no translation stays in English, and the values the engine understands never change
  eq("Italian", options(v[1], RETRO_LANGUAGE_ITALIAN), R"([{"k":"t_region","n":"Regione","i":"Dove era in vendita","c":"Sistema","d":"auto","v":"auto","o":[["auto","Automatica"],["50","50 Hz"]]},{"k":"t_filter","n":"Filter","i":"Softer picture","c":"Picture","d":"off","v":"off","o":[["off","Off"],["on","On"]]},{"k":"o_speed","n":"Velocità","i":"How fast","c":"","d":"1","v":"1","o":[["1","Normal"],["2","Doppia"]]}])");
  printf(bad ? "%d failed\n" : "options good\n", bad); return bad; }
