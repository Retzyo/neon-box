/* Loads an Android (bionic) arm64 Vulkan driver under glibc, gives it a make-believe Adreno 650 behind the KGSL interface, and
 * drives it: device, pipelines from several threads, render pass, submit. Nothing is drawn; it shows that the binary loads,
 * knows the GPU and compiles and records without crashing. */
#define _GNU_SOURCE
#include <dlfcn.h>
#include <link.h>
#include <elf.h>
#include <errno.h>
#include <fcntl.h>
#include <pthread.h>
#include <regex.h>
#include <sched.h>
#include <setjmp.h>
#include <stdarg.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/mman.h>
#include <sys/syscall.h>
#include <threads.h>
#include <time.h>
#include <signal.h>
#include <ucontext.h>
#include <unistd.h>
#include "msm_kgsl.h"
#define VK_NO_PROTOTYPES
#include <vulkan/vulkan_core.h>
#define CHECK(x) do { VkResult r_ = (x); if (r_) { printf("FAIL %s = %d (line %d)\n", #x, r_, __LINE__); exit(1); } } while (0)

/* ---- fake kernel ---- */
static int kfd = -1; static pthread_mutex_t kl = PTHREAD_MUTEX_INITIALIZER;
static struct { void *p; size_t n; uint64_t va; } bo[65536]; static int nbo = 1; static uint64_t nextva = 0x500000000ull; static uint32_t ts = 0; static int submits; static size_t ibs; static uint32_t nctx = 6, dead = 0; static int faulted;
static int f_open(const char *p, int fl, ...) {
    if (!strcmp(p, "/dev/kgsl-3d0")) { if (kfd < 0) kfd = memfd_create("kgsl", 0); return kfd; }
    if (!strncmp(p, "/dev/", 5)) { if (!strcmp(p, "/dev/urandom")||!strcmp(p,"/dev/null")) return open(p, fl); errno = ENOENT; return -1; }
    va_list a; va_start(a, fl); int m = va_arg(a, int); va_end(a); return open(p, fl, m);
}
static int f_close(int fd) { return fd == kfd ? 0 : close(fd); }
static int f_ioctl(int fd, unsigned long rq, void *arg) {
    if (fd != kfd) return ioctl(fd, rq, arg);
    switch (rq) {
    case IOCTL_KGSL_DEVICE_GETPROPERTY: {
        struct kgsl_device_getproperty *g = arg;
        switch (g->type) {
        case KGSL_PROP_DEVICE_INFO: { struct kgsl_devinfo *d = g->value; memset(d, 0, g->sizebytes); d->device_id = 1; d->chip_id = 0x06050002; d->gmem_sizebytes = 1152 * 1024; return 0; }
        case KGSL_PROP_UCHE_GMEM_VADDR: *(uint64_t *)g->value = 0x100000; return 0;
        case KGSL_PROP_HIGHEST_BANK_BIT: *(uint32_t *)g->value = 16; return 0;
        case KGSL_PROP_UBWC_MODE: *(uint32_t *)g->value = KGSL_UBWC_4_0; return 0;
        case KGSL_PROP_GPU_VA64_SIZE: *(uint64_t *)g->value = 1ull << 47; return 0;
        case KGSL_PROP_GPU_RESET_STAT: *(uint32_t *)g->value = dead && *(uint32_t *)g->value == dead ? 1 : 0; return 0;
        }
        errno = EINVAL; return -1; }
    case IOCTL_KGSL_GPUMEM_ALLOC_ID: {
        struct kgsl_gpumem_alloc_id *q = arg; pthread_mutex_lock(&kl); int id = nbo++; if (id >= 65536) { puts("FAIL: bo leak"); exit(1); }
        size_t n = (q->size + 4095) & ~4095ull; bo[id].n = n; bo[id].p = mmap(0, n, 3, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0); uint64_t al = 1 << 16; nextva = (nextva + al - 1) & ~(al - 1); bo[id].va = nextva; nextva += n; pthread_mutex_unlock(&kl);
        q->id = id; q->mmapsize = n; q->gpuaddr = bo[id].va; return 0; }
    case IOCTL_KGSL_GPUMEM_FREE_ID: return 0;
    case IOCTL_KGSL_GPUMEM_GET_INFO: { struct kgsl_gpumem_get_info *q = arg; if (!q->id || q->id >= nbo) { errno = EINVAL; return -1; } q->gpuaddr = bo[q->id].va; q->size = q->mmapsize = bo[q->id].n; return 0; }
    case IOCTL_KGSL_DRAWCTXT_CREATE: ((struct kgsl_drawctxt_create *)arg)->drawctxt_id = ++nctx; return 0;
    case IOCTL_KGSL_DRAWCTXT_DESTROY: return 0;
    case IOCTL_KGSL_GPU_COMMAND: { struct kgsl_gpu_command *c = arg; if (c->context_id == dead) { errno = ENOENT; return -1; } submits++; if (!faulted && getenv("FAULT") && submits == atoi(getenv("FAULT"))) { faulted = 1; dead = c->context_id; } const struct kgsl_command_object *o = (void *)(uintptr_t)c->cmdlist; for (unsigned i = 0; i < c->numcmds; i++) ibs += ((const struct kgsl_command_object *)((const char *)o + i * c->cmdsize))->size; c->timestamp = __atomic_add_fetch(&ts, 1, __ATOMIC_SEQ_CST); return 0; }
    case IOCTL_KGSL_CMDSTREAM_READTIMESTAMP_CTXTID: ((struct kgsl_cmdstream_readtimestamp_ctxtid *)arg)->timestamp = ts; return 0;
    case IOCTL_KGSL_DEVICE_WAITTIMESTAMP_CTXTID: if (((struct kgsl_device_waittimestamp_ctxtid *)arg)->context_id == dead) { errno = EDEADLK; return -1; } return 0;
    case IOCTL_KGSL_GPUMEM_SYNC_CACHE: case IOCTL_KGSL_GPUMEM_SYNC_CACHE_BULK: case IOCTL_KGSL_GPUOBJ_SYNC: return 0;
    }
    if (getenv("SIMV")) fprintf(stderr, "ioctl nr %lx unknown\n", rq & 0xff);
    errno = EINVAL; return -1;
}
static void *f_mmap(void *a, size_t n, int pr, int fl, int fd, off_t off) {
    if (fd == kfd && fd >= 0) { int id = off >> 12; return id > 0 && id < nbo ? bo[id].p : MAP_FAILED; }
    return mmap(a, n, pr, fl, fd, off);
}
static int f_munmap(void *a, size_t n) { for (int i = 1; i < nbo; i++) if (bo[i].p == a) return 0; return munmap(a, n); }
/* ---- bionic differences: smaller mutex, regex and jmp_buf ---- */
static void *tab[1 << 20]; static uint32_t ntab;
/* bionic's are 4-byte aligned: keep a 32-bit number there and the real object in a table */
static void *obj(void *m, int cond) {
    uint32_t *s = m, o = __atomic_load_n(s, __ATOMIC_ACQUIRE);
    if ((o >> 20) == 0x5A1) return tab[o & 0xFFFFF];
    void *n = calloc(1, 64); if (cond) pthread_cond_init(n, 0); else { pthread_mutexattr_t at; pthread_mutexattr_init(&at); pthread_mutexattr_settype(&at, PTHREAD_MUTEX_RECURSIVE); pthread_mutex_init(n, &at); }
    uint32_t id = __atomic_add_fetch(&ntab, 1, __ATOMIC_SEQ_CST); if (id >= 1 << 20) { puts("FAIL: table"); exit(1); } tab[id] = n;
    return __atomic_compare_exchange_n(s, &o, 0x5A100000 | id, 0, __ATOMIC_ACQ_REL, __ATOMIC_ACQUIRE) ? n : tab[o & 0xFFFFF];
}
static int m_init(void *m, ...) { *(uint32_t *)m = 0; return 0; } static int m_lock(void *m) { return pthread_mutex_lock(obj(m, 0)); } static int m_unlock(void *m) { return pthread_mutex_unlock(obj(m, 0)); } static int m_destroy(void *m) { return 0; }
static int c_wait(void *c, void *m) { return pthread_cond_wait(obj(c, 1), obj(m, 0)); } static int c_twait(void *c, void *m, const struct timespec *t) { return pthread_cond_timedwait(obj(c, 1), obj(m, 0), t); }
static int cn_sig(void *c) { return pthread_cond_signal(obj(c, 1)); } static int cn_bc(void *c) { return pthread_cond_broadcast(obj(c, 1)); }
static void v_noop() {} static int i_noop() { return 0; }
static int re_c(void *r, const char *p, int f) { regex_t *x = malloc(sizeof *x); *(void **)r = x; return regcomp(x, p, f); }
struct bm { int64_t so, eo; };
static int re_e(void *r, const char *s, size_t n, struct bm *m, int f) { regmatch_t t[16]; int k = regexec(*(void **)r, s, n > 16 ? 16 : n, t, f); if (!k) for (size_t i = 0; i < n && i < 16; i++) m[i].so = t[i].rm_so, m[i].eo = t[i].rm_eo; return k; }
static void re_f(void *r) { regfree(*(void **)r); free(*(void **)r); }
__asm__(".globl my_setjmp\nmy_setjmp: stp x19,x20,[x0]\nstp x21,x22,[x0,16]\nstp x23,x24,[x0,32]\nstp x25,x26,[x0,48]\nstp x27,x28,[x0,64]\nstp x29,x30,[x0,80]\nmov x2,sp\nstr x2,[x0,96]\nstp d8,d9,[x0,112]\nstp d10,d11,[x0,128]\nstp d12,d13,[x0,144]\nstp d14,d15,[x0,160]\nmov w0,0\nret\n"
        ".globl my_longjmp\nmy_longjmp: ldp x19,x20,[x0]\nldp x21,x22,[x0,16]\nldp x23,x24,[x0,32]\nldp x25,x26,[x0,48]\nldp x27,x28,[x0,64]\nldp x29,x30,[x0,80]\nldr x2,[x0,96]\nmov sp,x2\nldp d8,d9,[x0,112]\nldp d10,d11,[x0,128]\nldp d12,d13,[x0,144]\nldp d14,d15,[x0,160]\ncmp w1,0\ncsinc w0,w1,wzr,ne\nret\n"
        ".globl tls_desc\ntls_desc: ldr x0,[x0,8]\nret\n");
extern void my_setjmp(), my_longjmp(), tls_desc();
static int prop(const char *n, char *v) { v[0] = 0; return 0; } static int logw(int p, const char *t, const char *m) { if (p >= 5) fprintf(stderr, "[driver %d] %s\n", p, m); return 0; }
static const char *prog(void) { return "sim"; } static long f_syscall(long n, long a, long b, long c, long d, long e, long f) { return syscall(n, a, b, c, d, e, f); }
static int tcreate(pthread_t *t, void *(*f)(void *), void *a) { return pthread_create(t, 0, f, a) ? 2 : 0; }
static int tjoin(pthread_t t, int *r) { void *v; int k = pthread_join(t, &v); if (r) *r = (int)(intptr_t)v; return k ? 2 : 0; }
static void f_once(int *f, void (*fn)(void)) { pthread_once(f, fn); } static void amsg(const char *m) { fprintf(stderr, "abort: %s\n", m); }
static struct dl_phdr_info me; static Elf64_Phdr mph[16]; static size_t mtop;
static int phdrs(int (*cb)(struct dl_phdr_info *, size_t, void *), void *d) { return cb(&me, sizeof me, d); }
static int dla(const void *a, Dl_info *i) { if ((uint64_t)a - me.dlpi_addr >= mtop) return dladdr(a, i); memset(i, 0, sizeof *i); i->dli_fname = "driver.so"; i->dli_fbase = (void *)me.dlpi_addr; return 1; }
static long sc(int n) { switch (n) { case 0x27: case 0x28: return 4096; case 0x60: case 0x61: return 8; case 0x62: return 12l << 18; case 0x63: return 8l << 18; } return sysconf(n); }
static int nomod() { return -2; }
static struct { const char *n; void *f; } shim[] = { {"open", f_open}, {"close", f_close}, {"ioctl", f_ioctl}, {"mmap", f_mmap}, {"munmap", f_munmap}, {"pthread_mutex_init", m_init}, {"pthread_mutex_lock", m_lock}, {"pthread_mutex_unlock", m_unlock}, {"pthread_mutex_destroy", m_destroy},
    {"mtx_init", m_init}, {"mtx_lock", m_lock}, {"mtx_unlock", m_unlock}, {"mtx_destroy", v_noop}, {"pthread_cond_wait", c_wait}, {"pthread_cond_timedwait", c_twait}, {"cnd_wait", c_wait}, {"cnd_init", m_init}, {"pthread_cond_init", m_init}, {"pthread_cond_destroy", i_noop}, {"pthread_cond_signal", cn_sig}, {"pthread_cond_broadcast", cn_bc}, {"cnd_signal", cn_sig}, {"cnd_broadcast", cn_bc}, {"cnd_destroy", v_noop},
    {"regcomp", re_c}, {"regexec", re_e}, {"regfree", re_f}, {"setjmp", my_setjmp}, {"longjmp", my_longjmp}, {"__errno", __errno_location}, {"__system_property_get", prop}, {"__android_log_write", logw}, {"getprogname", prog}, {"android_set_abort_message", amsg}, {"__register_atfork", i_noop}, {"__sched_cpucount", __sched_cpucount},
    {"syscall", f_syscall}, {"thrd_create", tcreate}, {"thrd_join", tjoin}, {"call_once", f_once}, {"pthread_setschedparam", i_noop}, {"dl_iterate_phdr", phdrs}, {"dladdr", dla}, {"hw_get_module", nomod}, {"sysconf", sc}, {"__cxa_atexit", i_noop} };
static void nosuch(void) { fprintf(stderr, "FAIL: call to a function the simulator lacks\n"); abort(); }
static _Thread_local char tls[0x4000] __attribute__((aligned(4096)));
static void *look(const char *n) { for (size_t i = 0; i < sizeof shim / sizeof *shim; i++) if (!strcmp(n, shim[i].n)) return shim[i].f; return dlsym(RTLD_DEFAULT, n); }

static char *load(const char *path, void **hmi) {
    int fd = open(path, O_RDONLY); Elf64_Ehdr eh; pread(fd, &eh, sizeof eh, 0); Elf64_Phdr ph[16]; pread(fd, ph, eh.e_phnum * sizeof *ph, eh.e_phoff); size_t top = 0;
    for (int i = 0; i < eh.e_phnum; i++) if (ph[i].p_type == PT_LOAD && ph[i].p_vaddr + ph[i].p_memsz > top) top = ph[i].p_vaddr + ph[i].p_memsz;
    char *b = mmap(0, top + 0x10000, 7, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0); Elf64_Dyn *dy = 0;
    memcpy(mph, ph, sizeof ph); me.dlpi_addr = (uint64_t)b; me.dlpi_name = "driver.so"; me.dlpi_phdr = mph; me.dlpi_phnum = eh.e_phnum; mtop = top;
    for (int i = 0; i < eh.e_phnum; i++) { if (ph[i].p_type == PT_LOAD) pread(fd, b + ph[i].p_vaddr, ph[i].p_filesz, ph[i].p_offset); if (ph[i].p_type == PT_DYNAMIC) dy = (void *)(b + ph[i].p_vaddr); if (ph[i].p_type == PT_TLS && ph[i].p_memsz > sizeof tls - 64) abort(); }
    Elf64_Sym *st = 0; char *ss = 0; Elf64_Rela *r = 0, *jr = 0; size_t rn = 0, jn = 0, ian = 0; void (**ia)(void) = 0; uint32_t *gh = 0;
    for (; dy->d_tag; dy++) switch (dy->d_tag) { case DT_SYMTAB: st = (void *)(b + dy->d_un.d_ptr); break; case DT_STRTAB: ss = b + dy->d_un.d_ptr; break; case DT_RELA: r = (void *)(b + dy->d_un.d_ptr); break; case DT_RELASZ: rn = dy->d_un.d_val / 24; break; case DT_JMPREL: jr = (void *)(b + dy->d_un.d_ptr); break; case DT_PLTRELSZ: jn = dy->d_un.d_val / 24; break; case DT_INIT_ARRAY: ia = (void *)(b + dy->d_un.d_ptr); break; case DT_INIT_ARRAYSZ: ian = dy->d_un.d_val / 8; break; case DT_GNU_HASH: gh = (void *)(b + dy->d_un.d_ptr); }
    long tp; __asm__("mrs %0, tpidr_el0" : "=r"(tp)); long toff = (long)tls - tp; int missing = 0;
    for (int pass = 0; pass < 2; pass++) { Elf64_Rela *q = pass ? jr : r; size_t n = pass ? jn : rn;
        for (size_t i = 0; i < n; i++) { uint64_t *w = (void *)(b + q[i].r_offset); Elf64_Sym *s = st + ELF64_R_SYM(q[i].r_info); int ty = ELF64_R_TYPE(q[i].r_info); uint64_t v = 0;
            if (ty != R_AARCH64_RELATIVE && ty != R_AARCH64_TLSDESC) { if (s->st_shndx) v = (uint64_t)b + s->st_value; else { v = (uint64_t)look(ss + s->st_name); if (!v && ELF64_ST_BIND(s->st_info) != STB_WEAK) { missing++; fprintf(stderr, "simulator lacks %s\n", ss + s->st_name); v = (uint64_t)nosuch; } } }
            switch (ty) { case R_AARCH64_RELATIVE: *w = (uint64_t)b + q[i].r_addend; break; case R_AARCH64_ABS64: case R_AARCH64_GLOB_DAT: case R_AARCH64_JUMP_SLOT: *w = v ? v + q[i].r_addend : 0; break; case R_AARCH64_TLSDESC: w[0] = (uint64_t)tls_desc; w[1] = toff + s->st_value * !!ELF64_R_SYM(q[i].r_info) + q[i].r_addend; break; default: printf("FAIL reloc %d\n", ty); exit(1); } } }
    __builtin___clear_cache(b, b + top);
    for (size_t i = 0; i < ian; i++) if (ia[i]) ia[i]();
    uint32_t n = 0; for (uint32_t i = 0; i < gh[0]; i++) { uint32_t *bk = gh + 4 + gh[2] * 2; if (bk[i] > n) n = bk[i]; } for (uint32_t i = 0; i <= n + 4; i++) if (!strcmp(ss + st[i].st_name, "HMI")) { *hmi = b + st[i].st_value; break; }
    return b;
}
#define F(n) static PFN_##n n
F(vkCreateInstance); static PFN_vkGetInstanceProcAddr gip; F(vkEnumeratePhysicalDevices); F(vkGetPhysicalDeviceProperties); F(vkCreateDevice); F(vkGetDeviceQueue); F(vkGetPhysicalDeviceProperties2);
F(vkCreateShaderModule); F(vkCreatePipelineLayout); F(vkCreateRenderPass); F(vkCreateGraphicsPipelines); F(vkCreateImage); F(vkGetImageMemoryRequirements); F(vkAllocateMemory); F(vkBindImageMemory); F(vkCreateImageView); F(vkCreateFramebuffer); F(vkCreateCommandPool); F(vkAllocateCommandBuffers); F(vkBeginCommandBuffer); F(vkCmdBeginRenderPass); F(vkCmdBindPipeline); F(vkCmdDraw); F(vkCmdPushConstants); F(vkCmdEndRenderPass); F(vkEndCommandBuffer); F(vkCreateFence); F(vkQueueSubmit); F(vkWaitForFences); F(vkResetFences); F(vkDestroyPipeline); F(vkDeviceWaitIdle); F(vkEnumerateDeviceExtensionProperties); F(vkCreatePipelineCache); F(vkGetPipelineCacheData); F(vkCreateQueryPool); F(vkGetQueryPoolResults); F(vkResetQueryPool);
static VkDevice dev; static VkShaderModule vs, fs; static VkPipelineLayout lay; static VkRenderPass rp; static VkPipelineCache pc;
static uint32_t *spv(const char *p, size_t *n) { FILE *f = fopen(p, "rb"); uint32_t *b = malloc(1 << 20); *n = fread(b, 1, 1 << 20, f); fclose(f); return b; }
static VkPipeline pipe_(int k, int cull) {
    VkSpecializationMapEntry me = {0, 0, 4}; VkSpecializationInfo si = {1, &me, 4, &k};
    VkPipelineShaderStageCreateInfo st[2] = {{18, 0, 0, 1, vs, "main", 0}, {18, 0, 0, 16, fs, "main", &si}}; VkPipelineVertexInputStateCreateInfo vi = {19}; VkPipelineInputAssemblyStateCreateInfo ia = {20, 0, 0, 3, 0};
    VkPipelineViewportStateCreateInfo vp = {22, 0, 0, 1, &(VkViewport){0, 0, 1280, 720, 0, 1}, 1, &(VkRect2D){{0, 0}, {1280, 720}}}; VkPipelineRasterizationStateCreateInfo rs = {23, .cullMode = cull, .lineWidth = 1}; VkPipelineMultisampleStateCreateInfo ms = {24, .rasterizationSamples = 1};
    VkPipelineDepthStencilStateCreateInfo ds = {25, .depthTestEnable = 1, .depthWriteEnable = 1, .depthCompareOp = VK_COMPARE_OP_LESS, .stencilTestEnable = k & 1}; VkPipelineColorBlendAttachmentState ba = {k & 1, 6, 7, 0, 1, 0, 0, 15}; VkPipelineColorBlendStateCreateInfo cb = {26, .attachmentCount = 1, .pAttachments = &ba};
    VkGraphicsPipelineCreateInfo gi = {28, .stageCount = 2, .pStages = st, .pVertexInputState = &vi, .pInputAssemblyState = &ia, .pViewportState = &vp, .pRasterizationState = &rs, .pMultisampleState = &ms, .pDepthStencilState = &ds, .pColorBlendState = &cb, .layout = lay, .renderPass = rp};
    VkPipeline p; CHECK(vkCreateGraphicsPipelines(dev, pc, 1, &gi, 0, &p)); return p;
}
static void *builder(void *a) { for (int i = 0; i < (getenv("NP") ? atoi(getenv("NP")) : 40); i++) vkDestroyPipeline(dev, pipe_((intptr_t)a * 100 + i, i & 3), 0); return 0; }
static VkImageView image(VkFormat f, VkImageUsageFlags u, VkImageAspectFlags as) {
    VkImage im; VkImageCreateInfo ic = {14, .imageType = 1, .format = f, .extent = {1280, 720, 1}, .mipLevels = 1, .arrayLayers = 1, .samples = 1, .usage = u}; CHECK(vkCreateImage(dev, &ic, 0, &im)); VkMemoryRequirements mr; vkGetImageMemoryRequirements(dev, im, &mr);
    if (getenv("SIMV")) printf("image needs %lu, types %x\n", mr.size, mr.memoryTypeBits); VkDeviceMemory m; VkMemoryAllocateInfo ma = {5, 0, mr.size, __builtin_ctz(mr.memoryTypeBits)}; CHECK(vkAllocateMemory(dev, &ma, 0, &m)); CHECK(vkBindImageMemory(dev, im, m, 0)); VkImageViewCreateInfo vc = {15, .image = im, .viewType = 1, .format = f, .subresourceRange = {as, 0, 1, 0, 1}}; VkImageView v; CHECK(vkCreateImageView(dev, &vc, 0, &v)); return v;
}

/* CORPUS=list : compiles compute shaders one after the other and prints time and the compiler's own numbers. A line: file push-bytes n (binding type count)*n */
F(vkCreateDescriptorSetLayout); F(vkCreateComputePipelines); F(vkGetPipelineExecutablePropertiesKHR); F(vkGetPipelineExecutableStatisticsKHR);
static void corpus(VkInstance in) {
    FILE *f = fopen(getenv("CORPUS"), "r"); char p[512]; int push, nb; double all = 0; int reps = getenv("REPS") ? atoi(getenv("REPS")) : 1;
    vkCreateDescriptorSetLayout = (void *)gip(in, "vkCreateDescriptorSetLayout"); vkCreateComputePipelines = (void *)gip(in, "vkCreateComputePipelines"); vkGetPipelineExecutablePropertiesKHR = (void *)gip(in, "vkGetPipelineExecutablePropertiesKHR"); vkGetPipelineExecutableStatisticsKHR = (void *)gip(in, "vkGetPipelineExecutableStatisticsKHR");
    while (fscanf(f, "%511s %d %d", p, &push, &nb) == 3) {
        VkDescriptorSetLayoutBinding b[64]; for (int i = 0; i < nb; i++) { int k, t, n; fscanf(f, "%d %d %d", &k, &t, &n); b[i] = (VkDescriptorSetLayoutBinding){k, t, n, 32}; }
        VkDescriptorSetLayoutCreateInfo dc = {32, 0, 0, nb, b}; VkDescriptorSetLayout dl; CHECK(vkCreateDescriptorSetLayout(dev, &dc, 0, &dl)); VkPushConstantRange pr = {32, 0, push}; VkPipelineLayoutCreateInfo li = {30, 0, 0, 1, &dl, push ? 1 : 0, &pr}; VkPipelineLayout pl; CHECK(vkCreatePipelineLayout(dev, &li, 0, &pl));
        size_t n; VkShaderModuleCreateInfo sm = {16}; sm.pCode = spv(p, &n); sm.codeSize = n; VkShaderModule m; CHECK(vkCreateShaderModule(dev, &sm, 0, &m)); double best = 1e9; VkPipeline pi;
        for (int r = 0; r < reps; r++) { VkComputePipelineCreateInfo ci = {29, .flags = getenv("PLAIN") ? 0 : VK_PIPELINE_CREATE_CAPTURE_STATISTICS_BIT_KHR, .stage = {18, 0, 0, 32, m, "main", 0}, .layout = pl}; struct timespec a, z; clock_gettime(CLOCK_THREAD_CPUTIME_ID, &a); CHECK(vkCreateComputePipelines(dev, 0, 1, &ci, 0, &pi)); clock_gettime(CLOCK_THREAD_CPUTIME_ID, &z); double t = (z.tv_sec - a.tv_sec) * 1e3 + (z.tv_nsec - a.tv_nsec) / 1e6; if (t < best) best = t; if (r < reps - 1) vkDestroyPipeline(dev, pi, 0); }
        all += best; VkPipelineExecutableInfoKHR ei = {VK_STRUCTURE_TYPE_PIPELINE_EXECUTABLE_INFO_KHR, 0, pi, 0}; uint32_t ns = getenv("PLAIN") ? 0 : 64; VkPipelineExecutableStatisticKHR st[64]; for (int i = 0; i < 64; i++) st[i] = (VkPipelineExecutableStatisticKHR){VK_STRUCTURE_TYPE_PIPELINE_EXECUTABLE_STATISTIC_KHR}; if (ns) vkGetPipelineExecutableStatisticsKHR(dev, &ei, &ns, st);
        printf("C|%s|ms=%.2f", strrchr(p, '/') + 1, best); for (uint32_t i = 0; i < ns; i++) if (st[i].format == VK_PIPELINE_EXECUTABLE_STATISTIC_FORMAT_FLOAT64_KHR) printf("|%s=%.2f", st[i].name, st[i].value.f64); else printf("|%s=%lu", st[i].name, st[i].value.u64); puts(""); }
    if (getenv("PLAIN")) sleep(4); printf("corpus done, %.1f ms\nPASS\n", all); fflush(stdout); _exit(0);
}
static void boom(int g, siginfo_t *si, void *u) { ucontext_t *k = u; uint64_t pc = k->uc_mcontext.pc, *fp = (void *)k->uc_mcontext.regs[29]; fprintf(stderr, "FAIL signal %d addr %p pc %lx lr %lx", g, si->si_addr, pc - me.dlpi_addr, k->uc_mcontext.regs[30] - me.dlpi_addr); for (int i = 0; i < 8 && fp; i++, fp = (void *)fp[0]) fprintf(stderr, " %lx", fp[1] - me.dlpi_addr); fputs("\n", stderr); _exit(3); }
int main(int c, char **v) { struct sigaction sg = {.sa_sigaction = boom, .sa_flags = SA_SIGINFO}; sigaction(11, &sg, 0); sigaction(7, &sg, 0); sigaction(4, &sg, 0);
    setvbuf(stdout, 0, _IOLBF, 0); void *h = 0; load(v[1], &h); if (!h) { puts("FAIL: no HMI"); return 1; } puts("loaded, constructors ran");
    int (*op)(void *, const char *, void **) = **(int (***)(void *, const char *, void **))((char *)h + 32); void *hd; if (op(h, "vk0", &hd)) { puts("FAIL: open"); return 1; }
    vkCreateInstance = *(void **)((char *)hd + 128); gip = *(void **)((char *)hd + 136);
    VkApplicationInfo ai = {0, .apiVersion = VK_API_VERSION_1_3}; VkInstanceCreateInfo ii = {1, .pApplicationInfo = &ai}; VkInstance in; CHECK(vkCreateInstance(&ii, 0, &in));
#define G(n) n = (void *)gip(in, #n)
    G(vkEnumeratePhysicalDevices); G(vkGetPhysicalDeviceProperties); G(vkGetPhysicalDeviceProperties2); G(vkCreateDevice); G(vkGetDeviceQueue); G(vkEnumerateDeviceExtensionProperties); G(vkCreateShaderModule); G(vkCreatePipelineLayout); G(vkCreateRenderPass); G(vkCreateGraphicsPipelines); G(vkCreateImage); G(vkGetImageMemoryRequirements); G(vkAllocateMemory); G(vkBindImageMemory); G(vkCreateImageView); G(vkCreateFramebuffer); G(vkCreateCommandPool); G(vkAllocateCommandBuffers); G(vkBeginCommandBuffer); G(vkCmdBeginRenderPass); G(vkCmdBindPipeline); G(vkCmdDraw); G(vkCmdPushConstants); G(vkCmdEndRenderPass); G(vkEndCommandBuffer); G(vkCreateFence); G(vkQueueSubmit); G(vkWaitForFences); G(vkResetFences); G(vkDestroyPipeline); G(vkDeviceWaitIdle); G(vkCreatePipelineCache); G(vkGetPipelineCacheData); G(vkCreateQueryPool); G(vkGetQueryPoolResults); G(vkResetQueryPool);
    uint32_t n = 1; VkPhysicalDevice pd; VkResult er = vkEnumeratePhysicalDevices(in, &n, &pd); if (er < 0 || !n) { printf("FAIL: no GPU (%d)\n", er); return 1; }
    VkPhysicalDeviceDriverProperties dp = {VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_DRIVER_PROPERTIES}; VkPhysicalDeviceProperties2 p2 = {VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_PROPERTIES_2, &dp}; vkGetPhysicalDeviceProperties2(pd, &p2); printf("compute shared memory: %u bytes, build %u.%u.%u\n", p2.properties.limits.maxComputeSharedMemorySize, VK_API_VERSION_MAJOR(p2.properties.driverVersion), VK_API_VERSION_MINOR(p2.properties.driverVersion), VK_API_VERSION_PATCH(p2.properties.driverVersion)); uint32_t ne = 0; vkEnumerateDeviceExtensionProperties(pd, 0, &ne, 0); VkExtensionProperties *xp = malloc(ne * sizeof *xp); vkEnumerateDeviceExtensionProperties(pd, 0, &ne, xp);
    printf("GPU: %s | %s %s | Vulkan %u.%u.%u | %u extensions\n", p2.properties.deviceName, dp.driverName, dp.driverInfo, VK_API_VERSION_MAJOR(p2.properties.apiVersion), VK_API_VERSION_MINOR(p2.properties.apiVersion), VK_API_VERSION_PATCH(p2.properties.apiVersion), ne);
    if (c > 4) { FILE *f = fopen(v[4], "w"); for (uint32_t i = 0; i < ne; i++) fprintf(f, "%s\n", xp[i].extensionName); fclose(f); }
    float pr = 1; VkDeviceQueueCreateInfo qi = {2, .queueCount = 1, .pQueuePriorities = &pr}; VkDeviceCreateInfo di = {3, .queueCreateInfoCount = 1, .pQueueCreateInfos = &qi}; const char *ex = "VK_KHR_pipeline_executable_properties"; VkPhysicalDevicePipelineExecutablePropertiesFeaturesKHR xf = {VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_PIPELINE_EXECUTABLE_PROPERTIES_FEATURES_KHR, 0, 1}; VkPhysicalDeviceVulkan12Features f12 = {VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_2_FEATURES, &xf, .shaderFloat16 = 1}; VkPhysicalDeviceVulkan11Features f11 = {VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_1_FEATURES, &f12, .storageBuffer16BitAccess = 1}; if (getenv("CORPUS")) di.pNext = &f11, di.enabledExtensionCount = 1, di.ppEnabledExtensionNames = &ex; CHECK(vkCreateDevice(pd, &di, 0, &dev)); if (getenv("CORPUS")) corpus(in); VkQueue q; vkGetDeviceQueue(dev, 0, 0, &q); puts("device created");
    VkShaderModuleCreateInfo sm = {16}; sm.pCode = spv(v[2], &sm.codeSize); CHECK(vkCreateShaderModule(dev, &sm, 0, &vs)); sm.pCode = spv(v[3], &sm.codeSize); CHECK(vkCreateShaderModule(dev, &sm, 0, &fs));
    VkPushConstantRange pcr = {17, 0, 64}; VkPipelineLayoutCreateInfo li = {30, .pushConstantRangeCount = 1, .pPushConstantRanges = &pcr}; CHECK(vkCreatePipelineLayout(dev, &li, 0, &lay)); VkPipelineCacheCreateInfo pci = {17}; CHECK(vkCreatePipelineCache(dev, &pci, 0, &pc));
    VkAttachmentDescription at[2] = {{0, 37, 1, 1, 0, 2, 1, 0, 2}, {0, VK_FORMAT_D32_SFLOAT_S8_UINT, 1, 1, 1, 1, 1, 0, 3}}; VkAttachmentReference cr = {0, 2}, dr = {1, 3}; VkSubpassDescription sd = {.colorAttachmentCount = 1, .pColorAttachments = &cr, .pDepthStencilAttachment = &dr}; VkRenderPassCreateInfo ri = {38, .attachmentCount = 2, .pAttachments = at, .subpassCount = 1, .pSubpasses = &sd}; CHECK(vkCreateRenderPass(dev, &ri, 0, &rp));
    struct timespec t0, t1; clock_gettime(CLOCK_MONOTONIC, &t0); pthread_t th[4]; for (long i = 0; i < 4; i++) pthread_create(&th[i], 0, builder, (void *)i); for (int i = 0; i < 4; i++) pthread_join(th[i], 0); clock_gettime(CLOCK_MONOTONIC, &t1); printf("pipelines on 4 threads ok (%.1f s emulated)\n", t1.tv_sec - t0.tv_sec + (t1.tv_nsec - t0.tv_nsec) / 1e9);
    size_t cs = 0; CHECK(vkGetPipelineCacheData(dev, pc, &cs, 0)); printf("pipeline cache: %zu bytes\n", cs);
    VkImageView vw[2] = {image(37, 16 | 1, 1), image(VK_FORMAT_D32_SFLOAT_S8_UINT, 32, 6)}; VkFramebufferCreateInfo fi = {37, .renderPass = rp, .attachmentCount = 2, .pAttachments = vw, .width = 1280, .height = 720, .layers = 1}; VkFramebuffer fb; CHECK(vkCreateFramebuffer(dev, &fi, 0, &fb));
    VkCommandPoolCreateInfo cp = {39, 0, 2, 0}; VkCommandPool pool; CHECK(vkCreateCommandPool(dev, &cp, 0, &pool)); VkCommandBufferAllocateInfo ca = {40, 0, pool, 0, 1}; VkCommandBuffer cb; CHECK(vkAllocateCommandBuffers(dev, &ca, &cb)); VkFenceCreateInfo fc = {8}; VkFence fe; CHECK(vkCreateFence(dev, &fc, 0, &fe)); VkPipeline pl[2] = {pipe_(1, 0), pipe_(2, 0)};
    for (int f = 0; f < 300; f++) {
        VkCommandBufferBeginInfo bi = {42, 0, 1}; CHECK(vkBeginCommandBuffer(cb, &bi)); VkClearValue cv[2] = {{0}, {.depthStencil = {1, 0}}}; VkRenderPassBeginInfo rb = {43, 0, rp, fb, {{0, 0}, {1280, 720}}, 2, cv}; vkCmdBeginRenderPass(cb, &rb, 0); float z[16] = {f};
        for (int d = 0; d < 20; d++) { vkCmdBindPipeline(cb, 0, pl[d & 1]); vkCmdPushConstants(cb, lay, 17, 0, 64, z); vkCmdDraw(cb, 3 + 3 * d, 1, 0, 0); } vkCmdEndRenderPass(cb); CHECK(vkEndCommandBuffer(cb)); VkSubmitInfo su = {4, .commandBufferCount = 1, .pCommandBuffers = &cb}; CHECK(vkQueueSubmit(q, 1, &su, fe)); CHECK(vkWaitForFences(dev, 1, &fe, 1, 1000000000)); CHECK(vkResetFences(dev, 1, &fe)); }
    if (getenv("FLAGS")) { /* change the flags file while running, as the app does */
        FILE *ff = fopen(getenv("TU_DEBUG_FILE"), "w"); fputs(getenv("FLAGS"), ff); fclose(ff); usleep(300000); size_t was = ibs; int n0 = submits;
        for (int f = 0; f < 10; f++) { VkCommandBufferBeginInfo bi = {42, 0, 1}; CHECK(vkBeginCommandBuffer(cb, &bi)); VkClearValue cv[2] = {{0}, {.depthStencil = {1, 0}}}; VkRenderPassBeginInfo rb = {43, 0, rp, fb, {{0, 0}, {1280, 720}}, 2, cv}; vkCmdBeginRenderPass(cb, &rb, 0); float z[16] = {f};
            for (int d = 0; d < 20; d++) { vkCmdBindPipeline(cb, 0, pl[d & 1]); vkCmdPushConstants(cb, lay, 17, 0, 64, z); vkCmdDraw(cb, 3 + 3 * d, 1, 0, 0); } vkCmdEndRenderPass(cb); CHECK(vkEndCommandBuffer(cb)); VkSubmitInfo su = {4, .commandBufferCount = 1, .pCommandBuffers = &cb}; CHECK(vkQueueSubmit(q, 1, &su, fe)); CHECK(vkWaitForFences(dev, 1, &fe, 1, 1000000000)); CHECK(vkResetFences(dev, 1, &fe)); }
        printf("commands per frame: %zu before, %zu with '%s'\n", was / n0, (ibs - was) / (submits - n0), getenv("FLAGS")); }
    if (getenv("QUERY")) { VkQueryPoolCreateInfo qc = {11, .queryType = VK_QUERY_TYPE_OCCLUSION, .queryCount = 256}; VkQueryPool qp; CHECK(vkCreateQueryPool(dev, &qc, 0, &qp)); vkResetQueryPool(dev, qp, 0, 256); uint64_t rs[256] = {0}; clock_gettime(CLOCK_MONOTONIC, &t0); VkResult qr = vkGetQueryPoolResults(dev, qp, 0, getenv("QN") ? atoi(getenv("QN")) : 256, sizeof rs, rs, 8, VK_QUERY_RESULT_64_BIT | VK_QUERY_RESULT_WAIT_BIT); clock_gettime(CLOCK_MONOTONIC, &t1); printf("queries that never end: result %d after %.1f s, values %lu %lu\n", qr, t1.tv_sec - t0.tv_sec + (t1.tv_nsec - t0.tv_nsec) / 1e9, rs[0], rs[255]); if (qr) exit(1); }
    CHECK(vkDeviceWaitIdle(dev)); printf("300 frames recorded and submitted: %d submits, %zu bytes of GPU commands\nPASS\n", submits, ibs); fflush(stdout); _exit(0);
}
