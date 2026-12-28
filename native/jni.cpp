// Java bridge. GPL-3.0-or-later.
#include <android/native_window_jni.h>
#include <jni.h>
#include <pthread.h>
#include <thread>
#include <adrenotools/driver.h>
#include "common.h"
static JavaVM* gVm; static jclass gCls; static jmethodID gEvent; static Engine* gE = nullptr; static ANativeWindow* gWin = nullptr;
static std::string str(JNIEnv* e, jstring s) { if (!s) return ""; const char* c = e->GetStringUTFChars(s, nullptr); std::string r = c; e->ReleaseStringUTFChars(s, c); return r; }
// NewStringUTF aborts on invalid modified UTF-8, and cores can log anything, so go through bytes.
static jstring toJ(JNIEnv* e, const std::string& s) { std::u16string o; for (size_t i = 0; i < s.size();) { unsigned char c = s[i]; uint32_t v; int n; if (c < 0x80) { v = c; n = 1; } else if ((c >> 5) == 6) { v = c & 31; n = 2; } else if ((c >> 4) == 14) { v = c & 15; n = 3; } else if ((c >> 3) == 30) { v = c & 7; n = 4; } else { o += u'?'; i++; continue; } if (i + n > s.size()) { o += u'?'; break; } bool ok = true; for (int k = 1; k < n; k++) { unsigned char d = s[i + k]; if ((d >> 6) != 2) { ok = false; break; } v = v << 6 | (d & 63); } if (!ok) { o += u'?'; i++; continue; } i += n; if (v >= 0x10000) { v -= 0x10000; o += (char16_t)(0xD800 + (v >> 10)); o += (char16_t)(0xDC00 + (v & 1023)); } else o += (char16_t)v; } return e->NewString((const jchar*)o.data(), (jsize)o.size()); }
struct Att { JNIEnv* e = nullptr; bool own = false; Att() { if (gVm->GetEnv((void**)&e, JNI_VERSION_1_6) != JNI_OK) { gVm->AttachCurrentThread(&e, nullptr); own = true; } } ~Att() { if (own) gVm->DetachCurrentThread(); } };
static void emit(const char* t, const std::string& d) { Att a; jstring x = toJ(a.e, t), y = toJ(a.e, d); a.e->CallStaticVoidMethod(gCls, gEvent, x, y); if (a.e->ExceptionCheck()) a.e->ExceptionClear(); a.e->DeleteLocalRef(x); a.e->DeleteLocalRef(y); }
#define J(r, n) extern "C" JNIEXPORT r JNICALL Java_com_retsyo_neonbox_Native_##n
extern "C" JNIEXPORT jint JNI_OnLoad(JavaVM* vm, void*) { gVm = vm; JNIEnv* e; vm->GetEnv((void**)&e, JNI_VERSION_1_6); jclass c = e->FindClass("com/retsyo/neonbox/Native"); gCls = (jclass)e->NewGlobalRef(c); gEvent = e->GetStaticMethodID(c, "onEvent", "(Ljava/lang/String;Ljava/lang/String;)V"); return JNI_VERSION_1_6; }
J(void, start)(JNIEnv* e, jclass, jobjectArray kv) { if (gE) return; GameConfig c; int n = e->GetArrayLength(kv);
  for (int i = 0; i + 1 < n; i += 2) { auto a = (jstring)e->GetObjectArrayElement(kv, i), b = (jstring)e->GetObjectArrayElement(kv, i + 1); std::string k = str(e, a), v = str(e, b); e->DeleteLocalRef(a); e->DeleteLocalRef(b);
    if (k == "core") c.core = v; else if (k == "rom") c.rom = v; else if (k == "system") c.systemDir = v; else if (k == "saves") c.saveDir = v; else if (k == "sram") c.sramFile = v; else if (k == "auto") c.autoState = v; else if (k == "log") c.logFile = v; else if (k == "driverDir") c.driverDir = v; else if (k == "driverLib") c.driverLib = v; else if (k == "nativeLibs") c.nativeLibDir = v; else if (k == "vulkan") c.vulkan = v == "1"; else if (k == "filter") c.filter = atoi(v.c_str()); else if (k == "aspect") c.aspect = atoi(v.c_str()); else if (k == "top") c.portraitTop = strtof(v.c_str(), nullptr); else if (k == "audio") c.audio = v == "1"; else if (k == "latency") c.audioLatencyMs = atoi(v.c_str()); else if (k == "rewind") c.rewind = atoi(v.c_str()); else if (k == "pin") c.cpuPin = v == "1"; else if (k == "turbo") c.gpuTurbo = v == "1"; else if (k == "lang") c.language = atoi(v.c_str()); else if (k.rfind("dev.", 0) == 0) c.devices[atoi(k.c_str() + 4)] = atoi(v.c_str()); else if (k.rfind("opt.", 0) == 0) c.options[k.substr(4)] = v; }
  gE = new Engine(c, {emit});
  // Recompilers and big cores need far more stack than Android's default thread.
  pthread_attr_t at; pthread_attr_init(&at); pthread_attr_setstacksize(&at, 16 << 20); pthread_attr_setdetachstate(&at, PTHREAD_CREATE_DETACHED); pthread_t th; pthread_create(&th, &at, [](void*) -> void* { pthread_setname_np(pthread_self(), "NeonEmu"); JNIEnv* env; JavaVMAttachArgs aa{JNI_VERSION_1_6, "NeonEmu", nullptr}; gVm->AttachCurrentThread(&env, &aa); gE->run(); emit("closed", ""); gVm->DetachCurrentThread(); return nullptr; }, nullptr); pthread_attr_destroy(&at); }
J(void, surface)(JNIEnv* e, jclass, jobject s, jint w, jint h) { if (!gE) return; ANativeWindow* n = s ? ANativeWindow_fromSurface(e, s) : nullptr; if (n && n == gWin) { ANativeWindow_release(n); gE->setWindow(gWin, w, h); return; } gWin = n; if (n) ANativeWindow_setFrameRate(n, (float)gE->targetFps, ANATIVEWINDOW_FRAME_RATE_COMPATIBILITY_DEFAULT); gE->setWindow(n, w, h); }
J(void, button)(JNIEnv*, jclass, jint p, jint id, jboolean d) { if (gE) gE->setButton(p, id, d); }
J(void, axis)(JNIEnv*, jclass, jint p, jint s, jfloat x, jfloat y) { if (gE) gE->setAxis(p, s, x, y); }
J(void, pointer)(JNIEnv*, jclass, jfloat x, jfloat y, jboolean d) { if (gE) gE->setPointer(x, y, d); }
J(void, pause)(JNIEnv*, jclass, jboolean p) { if (gE) gE->setPaused(p); }
J(void, fast)(JNIEnv*, jclass, jint m) { if (gE) gE->setFast(m); }
J(void, rewind)(JNIEnv*, jclass, jboolean r) { if (gE) gE->setRewinding(r); }
J(void, stop)(JNIEnv*, jclass) { if (gE) gE->requestStop(); }
J(void, option)(JNIEnv* e, jclass, jstring k, jstring v) { if (!gE) return; std::string a = str(e, k), b = str(e, v); gE->post([=] { gE->setOption(a, b); }); }
J(void, view)(JNIEnv*, jclass, jint f, jint a, jfloat t) { if (gE) gE->post([=] { if (gE->video) { gE->video->filter = f; gE->video->layout.aspect = a; gE->video->layout.portraitTop = t; } }); }
J(void, command)(JNIEnv* e, jclass, jstring c, jstring a) { if (!gE) return; std::string k = str(e, c), v = str(e, a); gE->post([=] { std::string r = "0"; if (k == "autosave") { gE->autoSave(v); return; } if (k == "save") r = gE->saveState(v) ? "1" : "0"; else if (k == "load") r = gE->loadState(v) ? "1" : "0"; else if (k == "reset") { gE->reset(); r = "1"; } else if (k == "disc") r = gE->changeDisc(atoi(v.c_str())) ? "1" : "0"; else if (k == "options") r = gE->optionsJson(); else if (k == "discs") r = gE->discJson(); emit(k.c_str(), r); }); }
J(jint, pinHot)(JNIEnv*, jclass) { static const std::vector<int> fast = perfFastCores(); return pinHot(fast); }
J(void, gpuTurbo)(JNIEnv*, jclass, jboolean on) { adrenotools_set_turbo(on); }
// The Switch engine writes its log with fopen from the same system library (common/fs/file.cpp), and only flushes it after an error.
J(void, flushLogs)(JNIEnv*, jclass) { fflush(nullptr); }
