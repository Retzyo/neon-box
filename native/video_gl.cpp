// OpenGL ES backend. The core renders in its own shared context so it can never disturb ours.
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>
#include <dlfcn.h>
#include "common.h"
#include <algorithm>
#include "filter_glsl.h"
#ifdef __ANDROID__
#include <android/native_window.h>
#endif

static GLuint gCoreFbo = 0;
uintptr_t glCurrentFbo() { return gCoreFbo; }
retro_proc_address_t glProc(const char* n) { auto p = (retro_proc_address_t)eglGetProcAddress(n); if (!p) { static void* l = dlopen("libGLESv3.so", RTLD_NOW); if (l) p = (retro_proc_address_t)dlsym(l, n); } return p; }

class GlVideo final : public Video {
  EGLDisplay dpy_ = EGL_NO_DISPLAY; EGLConfig cfg_{}; EGLContext ctx_ = EGL_NO_CONTEXT, core_ = EGL_NO_CONTEXT; EGLSurface win_ = EGL_NO_SURFACE, pbuf_ = EGL_NO_SURFACE, corePbuf_ = EGL_NO_SURFACE;
  NBWindow* nw_ = nullptr; int w_ = 0, h_ = 0; GLuint prog_ = 0, vao_ = 0, tex_ = 0; int texW_ = 0, texH_ = 0; retro_pixel_format texF_ = RETRO_PIXEL_FORMAT_UNKNOWN;
  GLuint hwTex_ = 0, depth_ = 0; unsigned maxW_ = 0, maxH_ = 0; retro_hw_render_callback* cb_ = nullptr; GLsync frontFence_ = nullptr; std::vector<uint8_t> conv_; bool haveSoft_ = false;
  GLint uRect_, uUv_, uSrc_, uDst_, uMode_, uRot_, uSwap_;
  bool current(EGLContext c, EGLSurface s) { if (eglGetCurrentContext() == c && eglGetCurrentSurface(EGL_DRAW) == s) return true; bool ok = eglMakeCurrent(dpy_, s, s, c); if (!ok) nbLog("eglMakeCurrent %x", eglGetError()); return ok; }
  bool front() { return current(ctx_, win_ != EGL_NO_SURFACE ? win_ : pbuf_); }
 public:
  bool init(const GameConfig&, std::string& err) override {
#ifdef __ANDROID__
    dpy_ = eglGetDisplay(EGL_DEFAULT_DISPLAY);
#else
    auto gp = (PFNEGLGETPLATFORMDISPLAYEXTPROC)eglGetProcAddress("eglGetPlatformDisplayEXT"); dpy_ = gp(EGL_PLATFORM_SURFACELESS_MESA, EGL_DEFAULT_DISPLAY, nullptr);
#endif
    if (!eglInitialize(dpy_, nullptr, nullptr)) { err = "gles"; return false; } eglBindAPI(EGL_OPENGL_ES_API);
    EGLint a[] = {EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT, EGL_SURFACE_TYPE,
#ifdef __ANDROID__
      EGL_WINDOW_BIT | EGL_PBUFFER_BIT,
#else
      EGL_PBUFFER_BIT,
#endif
      EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 0, EGL_DEPTH_SIZE, 0, EGL_NONE}; EGLint n = 0;
    EGLConfig all[64]; if (!eglChooseConfig(dpy_, a, all, 64, &n) || !n) { err = "gles"; return false; } cfg_ = all[0];
    for (int i = 0; i < n; i++) { EGLint r = 0, d = 0; eglGetConfigAttrib(dpy_, all[i], EGL_RED_SIZE, &r); eglGetConfigAttrib(dpy_, all[i], EGL_DEPTH_SIZE, &d); if (r == 8 && d == 0) { cfg_ = all[i]; break; } }
    for (int minor = 2; minor >= 0 && ctx_ == EGL_NO_CONTEXT; minor--) { EGLint c[] = {EGL_CONTEXT_MAJOR_VERSION, 3, EGL_CONTEXT_MINOR_VERSION, minor, EGL_NONE}; ctx_ = eglCreateContext(dpy_, cfg_, EGL_NO_CONTEXT, c); if (ctx_ != EGL_NO_CONTEXT) core_ = eglCreateContext(dpy_, cfg_, ctx_, c); }
    EGLint p[] = {EGL_WIDTH, 16, EGL_HEIGHT, 16, EGL_NONE}; pbuf_ = eglCreatePbufferSurface(dpy_, cfg_, p); corePbuf_ = eglCreatePbufferSurface(dpy_, cfg_, p);
    if (ctx_ == EGL_NO_CONTEXT || core_ == EGL_NO_CONTEXT || !front()) { err = "gles"; return false; }
    gpuName = std::string((const char*)glGetString(GL_RENDERER)) + " / " + (const char*)glGetString(GL_VERSION); nbLog("GL %s", gpuName.c_str());
    GLint gj = 3, gn = 0; glGetIntegerv(GL_MAJOR_VERSION, &gj); glGetIntegerv(GL_MINOR_VERSION, &gn); bool es31 = gj > 3 || gn >= 1; std::string head = es31 ? "#version 310 es\n#define NB_GATHER\n" : "#version 300 es\n";
    std::string vs = head + "uniform vec4 rect,uvr;uniform int rot;out highp vec2 uv;void main(){vec2 c=vec2(float(gl_VertexID&1),float(gl_VertexID>>1));gl_Position=vec4(mix(rect.xy,rect.zw,c),0.,1.);vec2 t=c;if(rot==1)t=vec2(1.-c.y,c.x);else if(rot==2)t=vec2(1.)-c;else if(rot==3)t=vec2(c.y,1.-c.x);uv=mix(uvr.xy,uvr.zw,t);}";
    std::string fs = (head + "precision highp float;precision highp int;uniform sampler2D tex;uniform vec4 src,dst;uniform int mode;uniform bool swap;in vec2 uv;out vec4 o;\n") + FILTER_GLSL + "void main(){vec3 c=picture(uv,src,dst,mode);o=vec4(swap?c.bgr:c,1.);}";
    auto sh = [&](GLenum t, const char* s) { GLuint x = glCreateShader(t); glShaderSource(x, 1, &s, nullptr); glCompileShader(x); GLint ok; glGetShaderiv(x, GL_COMPILE_STATUS, &ok); if (!ok) { char b[1024]; glGetShaderInfoLog(x, 1024, nullptr, b); nbLog("shader: %s", b); err = "shader"; } return x; };
    prog_ = glCreateProgram(); glAttachShader(prog_, sh(GL_VERTEX_SHADER, vs.c_str())); glAttachShader(prog_, sh(GL_FRAGMENT_SHADER, fs.c_str())); glLinkProgram(prog_); if (!err.empty()) return false;
    uRect_ = glGetUniformLocation(prog_, "rect"); uUv_ = glGetUniformLocation(prog_, "uvr"); uSrc_ = glGetUniformLocation(prog_, "src"); uDst_ = glGetUniformLocation(prog_, "dst"); uMode_ = glGetUniformLocation(prog_, "mode"); uRot_ = glGetUniformLocation(prog_, "rot"); uSwap_ = glGetUniformLocation(prog_, "swap");
    glGenVertexArrays(1, &vao_); glGenTextures(1, &tex_); return true; }
  void setWindow(NBWindow* nw, int w, int h) override {
#ifdef __ANDROID__
    w_ = w; h_ = h; if (nw == nw_ && win_ != EGL_NO_SURFACE) return;
    eglMakeCurrent(dpy_, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT); if (win_ != EGL_NO_SURFACE) { eglDestroySurface(dpy_, win_); win_ = EGL_NO_SURFACE; } if (nw_) ANativeWindow_release(nw_); nw_ = nw;
    if (nw_) { win_ = eglCreateWindowSurface(dpy_, cfg_, nw_, nullptr); if (win_ == EGL_NO_SURFACE) nbLog("window surface failed %x", eglGetError()); front(); eglSwapInterval(dpy_, 1); } else front();
#else
    (void)nw; w_ = w; h_ = h; EGLint p[] = {EGL_WIDTH, w, EGL_HEIGHT, h, EGL_NONE}; eglMakeCurrent(dpy_, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT); if (win_ != EGL_NO_SURFACE) eglDestroySurface(dpy_, win_); win_ = eglCreatePbufferSurface(dpy_, cfg_, p); front();
#endif
  }
  void makeTarget(unsigned w, unsigned h) { // core context current
    if (gCoreFbo) { glDeleteFramebuffers(1, &gCoreFbo); glDeleteTextures(1, &hwTex_); if (depth_) glDeleteRenderbuffers(1, &depth_); depth_ = 0; }
    maxW_ = w; maxH_ = h; glGenTextures(1, &hwTex_); glBindTexture(GL_TEXTURE_2D, hwTex_); glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGBA8, w, h); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    glGenFramebuffers(1, &gCoreFbo); glBindFramebuffer(GL_FRAMEBUFFER, gCoreFbo); glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, hwTex_, 0);
    if (cb_->depth) { glGenRenderbuffers(1, &depth_); glBindRenderbuffer(GL_RENDERBUFFER, depth_); glRenderbufferStorage(GL_RENDERBUFFER, cb_->stencil ? GL_DEPTH24_STENCIL8 : GL_DEPTH_COMPONENT24, w, h); glFramebufferRenderbuffer(GL_FRAMEBUFFER, cb_->stencil ? GL_DEPTH_STENCIL_ATTACHMENT : GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depth_); }
    glClearColor(0, 0, 0, 1); glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT | GL_STENCIL_BUFFER_BIT); glBindTexture(GL_TEXTURE_2D, 0); }
  bool attachCore(retro_hw_render_callback* cb, unsigned mw, unsigned mh, std::string& err) override { cb_ = cb; if (!current(core_, corePbuf_)) { err = "gles"; return false; } GLint lim = 0; glGetIntegerv(GL_MAX_TEXTURE_SIZE, &lim); makeTarget(std::min(mw ? mw : 1024, (unsigned)lim), std::min(mh ? mh : 1024, (unsigned)lim)); if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) { err = "fbo"; return false; } cb_->context_reset(); return true; }
  void beginFrame() override { if (!cb_) return; current(core_, corePbuf_); if (frontFence_) { glWaitSync(frontFence_, 0, GL_TIMEOUT_IGNORED); glDeleteSync(frontFence_); frontFence_ = nullptr; } }
  void upload(const SoftFrame& f) { const uint8_t* d = (const uint8_t*)f.data; int bpp = f.fmt == RETRO_PIXEL_FORMAT_XRGB8888 ? 4 : 2; size_t pitch = f.pitch;
    if (f.fmt == RETRO_PIXEL_FORMAT_0RGB1555) { conv_.resize(f.w * f.h * 2); for (unsigned y = 0; y < f.h; y++) { auto s = (const uint16_t*)(d + y * f.pitch); auto o = (uint16_t*)conv_.data() + y * f.w; for (unsigned x = 0; x < f.w; x++) { uint16_t p = s[x]; o[x] = (uint16_t)((p & 0x7FE0) << 1 | (p & 0x1F)); } } d = conv_.data(); pitch = f.w * 2; }
    glBindTexture(GL_TEXTURE_2D, tex_);
    if (texW_ != (int)f.w || texH_ != (int)f.h || texF_ != f.fmt) { texW_ = f.w; texH_ = f.h; texF_ = f.fmt; if (bpp == 4) glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, f.w, f.h, 0, GL_RGBA, GL_UNSIGNED_BYTE, nullptr); else glTexImage2D(GL_TEXTURE_2D, 0, GL_RGB565, f.w, f.h, 0, GL_RGB, GL_UNSIGNED_SHORT_5_6_5, nullptr);
      glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE); }
    glPixelStorei(GL_UNPACK_ALIGNMENT, bpp); glPixelStorei(GL_UNPACK_ROW_LENGTH, (GLint)(pitch / bpp)); glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, f.w, f.h, bpp == 4 ? GL_RGBA : GL_RGB, bpp == 4 ? GL_UNSIGNED_BYTE : GL_UNSIGNED_SHORT_5_6_5, d); haveSoft_ = true; }
  void present(const SoftFrame* s, bool hw, unsigned w, unsigned h, bool draw) override {
    if (!s && !hw) { if (cb_ || !draw) return; }
    if (hw) { GLsync f = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0); glFlush(); if (!draw || win_ == EGL_NO_SURFACE) { glDeleteSync(f); return; } if (!front()) return; glWaitSync(f, 0, GL_TIMEOUT_IGNORED); glDeleteSync(f); }
    else { if (!draw || win_ == EGL_NO_SURFACE || !front()) return; if (s) upload(*s); if (!haveSoft_) return; }
    Rect r = layout.fit(w_, h_); glBindFramebuffer(GL_FRAMEBUFFER, 0); glViewport(0, 0, w_, h_); glDisable(GL_BLEND); glDisable(GL_SCISSOR_TEST); glClearColor(0, 0, 0, 1); glClear(GL_COLOR_BUFFER_BIT);
    glUseProgram(prog_); glBindVertexArray(vao_); glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, hw ? hwTex_ : tex_);
    glUniform4f(uRect_, r.x0 / w_ * 2 - 1, 1 - r.y1 / h_ * 2, r.x1 / w_ * 2 - 1, 1 - r.y0 / h_ * 2);   // bottom-left, top-right
    float tw = hw ? (float)maxW_ : (float)w, th = hw ? (float)maxH_ : (float)h, u = w / tw, v = h / th;
    if (hw && cb_->bottom_left_origin) glUniform4f(uUv_, 0, 0, u, v); else glUniform4f(uUv_, 0, v, u, 0);
    glUniform4f(uSrc_, (float)w, (float)h, tw, th); glUniform4f(uDst_, r.x1 - r.x0, r.y1 - r.y0, 0, 0); glUniform1i(uMode_, filter); glUniform1i(uRot_, layout.rotation); glUniform1i(uSwap_, !hw && texF_ == RETRO_PIXEL_FORMAT_XRGB8888);
    glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    if (hw) { if (frontFence_) glDeleteSync(frontFence_); frontFence_ = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0); }
#ifdef __ANDROID__
    int64_t t = nowNs(); if (!eglSwapBuffers(dpy_, win_)) { EGLint e = eglGetError(); nbLog("swap %x", e); } shownNs += nowNs() - t;
#else
    glFlush();
#endif
  }
  void detachCore() override { if (cb_ && current(core_, corePbuf_) && cb_->context_destroy) cb_->context_destroy(); cb_ = nullptr; }
  bool capture(std::vector<uint8_t>& o, int& w, int& h) override { front(); o.resize((size_t)w_ * h_ * 4); glReadPixels(0, 0, w_, h_, GL_RGBA, GL_UNSIGNED_BYTE, o.data()); w = w_; h = h_; std::vector<uint8_t> f(o.size()); for (int y = 0; y < h_; y++) memcpy(&f[(size_t)y * w_ * 4], &o[(size_t)(h_ - 1 - y) * w_ * 4], w_ * 4); o.swap(f); return true; }
  ~GlVideo() override { if (dpy_ != EGL_NO_DISPLAY) { eglMakeCurrent(dpy_, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT); if (win_ != EGL_NO_SURFACE) eglDestroySurface(dpy_, win_); if (core_) eglDestroyContext(dpy_, core_); if (ctx_) eglDestroyContext(dpy_, ctx_); }
#ifdef __ANDROID__
    if (nw_) ANativeWindow_release(nw_);
#endif
    gCoreFbo = 0; }
};
Video* makeGlVideo() { return new GlVideo; }
