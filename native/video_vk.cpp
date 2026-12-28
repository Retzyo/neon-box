// Vulkan backend with optional user-supplied Adreno driver (libadrenotools). GPL-3.0-or-later.
#define VK_NO_PROTOTYPES
#ifdef __ANDROID__
#define VK_USE_PLATFORM_ANDROID_KHR 1
#include <android/native_window.h>
#include <adrenotools/driver.h>
#endif
#include <vulkan/vulkan.h>
#include <dlfcn.h>
#include <algorithm>
#include "common.h"
#include "libretro_vulkan.h"
#include "shaders_spv.h"

#define VKI(X) X(DestroyInstance) X(EnumeratePhysicalDevices) X(GetPhysicalDeviceProperties) X(GetPhysicalDeviceFeatures) X(GetPhysicalDeviceQueueFamilyProperties) X(GetPhysicalDeviceMemoryProperties) X(CreateDevice) X(GetDeviceProcAddr) X(DestroySurfaceKHR) X(GetPhysicalDeviceSurfaceSupportKHR) X(GetPhysicalDeviceSurfaceCapabilitiesKHR) X(GetPhysicalDeviceSurfaceFormatsKHR) X(EnumerateDeviceExtensionProperties)
#define VKD(X) X(DestroyDevice) X(GetDeviceQueue) X(DeviceWaitIdle) X(QueueSubmit) X(QueuePresentKHR) X(CreateSwapchainKHR) X(DestroySwapchainKHR) X(GetSwapchainImagesKHR) X(AcquireNextImageKHR) X(CreateImageView) X(DestroyImageView) X(CreateRenderPass) X(DestroyRenderPass) X(CreateFramebuffer) X(DestroyFramebuffer) X(CreateShaderModule) X(DestroyShaderModule) X(CreatePipelineLayout) X(DestroyPipelineLayout) X(CreateGraphicsPipelines) X(DestroyPipeline) X(CreateDescriptorSetLayout) X(DestroyDescriptorSetLayout) X(CreateDescriptorPool) X(DestroyDescriptorPool) X(AllocateDescriptorSets) X(UpdateDescriptorSets) X(CreateSampler) X(DestroySampler) X(CreateCommandPool) X(DestroyCommandPool) X(AllocateCommandBuffers) X(ResetCommandPool) X(BeginCommandBuffer) X(EndCommandBuffer) X(CmdPipelineBarrier) X(CmdBeginRenderPass) X(CmdEndRenderPass) X(CmdBindPipeline) X(CmdBindDescriptorSets) X(CmdPushConstants) X(CmdSetViewport) X(CmdSetScissor) X(CmdDraw) X(CreateFence) X(DestroyFence) X(WaitForFences) X(ResetFences) X(CreateSemaphore) X(DestroySemaphore) X(CreateBuffer) X(DestroyBuffer) X(GetBufferMemoryRequirements) X(AllocateMemory) X(FreeMemory) X(BindBufferMemory) X(MapMemory) X(CmdCopyImageToBuffer) X(CreateImage) X(DestroyImage) X(GetImageMemoryRequirements) X(BindImageMemory) X(CmdCopyBufferToImage)
#define D(n) static PFN_vk##n n;
VKI(D) VKD(D)
#undef D
static PFN_vkGetInstanceProcAddr gipa;
static VkInstance gInst; static std::vector<const char*> gNeedInstExt, gNeedDevExt;

static VkInstance wrapInstance(void*, const VkInstanceCreateInfo* ci) {
  VkInstanceCreateInfo c = *ci; std::vector<const char*> e(c.ppEnabledExtensionNames, c.ppEnabledExtensionNames + c.enabledExtensionCount);
  for (auto n : gNeedInstExt) if (std::none_of(e.begin(), e.end(), [&](const char* x) { return !strcmp(x, n); })) e.push_back(n);
  c.enabledExtensionCount = (uint32_t)e.size(); c.ppEnabledExtensionNames = e.data(); VkInstance i = VK_NULL_HANDLE; auto f = (PFN_vkCreateInstance)gipa(nullptr, "vkCreateInstance"); VkResult r = f(&c, nullptr, &i); if (r) nbLog("vkCreateInstance %d", r); return r ? VK_NULL_HANDLE : i; }
static VkDevice wrapDevice(VkPhysicalDevice gpu, void*, const VkDeviceCreateInfo* ci) {
  VkDeviceCreateInfo c = *ci; std::vector<const char*> e(c.ppEnabledExtensionNames, c.ppEnabledExtensionNames + c.enabledExtensionCount);
  for (auto n : gNeedDevExt) if (std::none_of(e.begin(), e.end(), [&](const char* x) { return !strcmp(x, n); })) e.push_back(n);
  c.enabledExtensionCount = (uint32_t)e.size(); c.ppEnabledExtensionNames = e.data(); VkDevice d = VK_NULL_HANDLE; VkResult r = CreateDevice(gpu, &c, nullptr, &d); if (r) nbLog("vkCreateDevice %d", r); return r ? VK_NULL_HANDLE : d; }

class VkVideo final : public Video {
  static constexpr uint32_t N = 3;
  struct Frame { VkCommandPool pool{}; VkCommandBuffer cmd{}; VkFence fence{}; VkSemaphore acquire{}; VkDescriptorSet set{}; bool pending = false; } f_[N];
  struct Img { VkImage img{}; VkImageView view{}; VkFramebuffer fb{}; VkSemaphore done{}; };
  const retro_hw_render_context_negotiation_interface_vulkan* neg_ = nullptr; void* lib_ = nullptr; GameConfig cfg_; bool coreMadeDevice_ = false;
  VkPhysicalDevice gpu_{}; VkDevice dev_{}; VkQueue q_{}, pq_{}; uint32_t qf_ = 0, pqf_ = 0; VkSurfaceKHR surf_{}; VkSwapchainKHR sc_{}; VkFormat fmt_ = VK_FORMAT_UNDEFINED; VkExtent2D ext_{}; std::vector<Img> im_;
  VkRenderPass rp_{}; VkPipelineLayout pl_{}; VkPipeline pipe_{}; VkDescriptorSetLayout dsl_{}; VkDescriptorPool dp_{}; VkSampler samp_{}; NBWindow* nw_ = nullptr; int w_ = 0, h_ = 0; uint32_t idx_ = 0; bool dirty_ = false; bool dead_ = false;
  retro_hw_render_callback* cb_ = nullptr; retro_hw_render_interface_vulkan if_{}; std::mutex qm_;
  // state handed over by the core for this frame
  retro_vulkan_image cur_{}; bool haveImg_ = false; std::vector<VkSemaphore> waits_; std::vector<VkCommandBuffer> cmds_; uint32_t srcQf_ = VK_QUEUE_FAMILY_IGNORED; VkSemaphore sig_{};
  // reused every frame, so showing a picture does not ask for memory
  std::vector<VkSemaphore> subWait_, subSig_; std::vector<VkPipelineStageFlags> subStage_; std::vector<VkCommandBuffer> subCmd_;
  bool cap_ = false; VkBuffer capB_{}; VkDeviceMemory capM_{}; int lastImg_ = -1;
#define SELF ((VkVideo*)h)
  static void sSetImage(void* h, const retro_vulkan_image* i, uint32_t n, const VkSemaphore* s, uint32_t q) { SELF->haveImg_ = i != nullptr; if (i) SELF->cur_ = *i; SELF->waits_.assign(s, s + n); SELF->srcQf_ = q; }
  static uint32_t sIdx(void* h) { return SELF->idx_; } static uint32_t sMask(void*) { return (1u << N) - 1; }
  static void sCmds(void* h, uint32_t n, const VkCommandBuffer* c) { SELF->cmds_.assign(c, c + n); }
  static void sWait(void* h) { SELF->waitFrame(SELF->idx_); } static void sLock(void* h) { SELF->qm_.lock(); } static void sUnlock(void* h) { SELF->qm_.unlock(); }
  static void sSig(void* h, VkSemaphore s) { SELF->sig_ = s; }
  void waitFrame(uint32_t i) { if (f_[i].pending) { int64_t t = nowNs(); VkResult r = WaitForFences(dev_, 1, &f_[i].fence, VK_TRUE, 5000000000ull); gpuNs += nowNs() - t; f_[i].pending = false; if (r) lost(r); else ResetFences(dev_, 1, &f_[i].fence); } }
  void lost(VkResult r) { if (dead_) return; dead_ = true; nbLog("GPU stopped answering (%d)", r); Engine::self->ev.emit("error", "device_lost"); Engine::self->requestStop(); }
 public:
  explicit VkVideo(const retro_hw_render_context_negotiation_interface* n) { if (n && n->interface_type == RETRO_HW_RENDER_CONTEXT_NEGOTIATION_INTERFACE_VULKAN) neg_ = (decltype(neg_))n; }
  bool init(const GameConfig& c, std::string& err) override { cfg_ = c;
#ifdef __ANDROID__
    if (!c.driverDir.empty() && !c.driverLib.empty()) { lib_ = adrenotools_open_libvulkan(RTLD_NOW, ADRENOTOOLS_DRIVER_CUSTOM, nullptr, c.nativeLibDir.c_str(), c.driverDir.c_str(), c.driverLib.c_str(), nullptr, nullptr); nbLog("custom driver %s: %s", c.driverLib.c_str(), lib_ ? "loaded" : "failed"); if (!lib_) Engine::self->ev.emit("driver_failed", ""); }
    if (!lib_) lib_ = dlopen("libvulkan.so", RTLD_NOW); if (c.gpuTurbo) adrenotools_set_turbo(true);
#else
    lib_ = dlopen("libvulkan.so.1", RTLD_NOW);
#endif
    if (!lib_ || !(gipa = (PFN_vkGetInstanceProcAddr)dlsym(lib_, "vkGetInstanceProcAddr"))) { err = "vulkan"; return false; }
    gNeedInstExt = {VK_KHR_SURFACE_EXTENSION_NAME,
#ifdef __ANDROID__
      VK_KHR_ANDROID_SURFACE_EXTENSION_NAME
#else
      VK_EXT_HEADLESS_SURFACE_EXTENSION_NAME
#endif
    }; gNeedDevExt = {VK_KHR_SWAPCHAIN_EXTENSION_NAME};
    VkApplicationInfo def{VK_STRUCTURE_TYPE_APPLICATION_INFO, nullptr, "Neon Box", 1, "Neon Box", 1, VK_API_VERSION_1_1}; const VkApplicationInfo* app = neg_ && neg_->get_application_info ? neg_->get_application_info() : nullptr; if (!app) app = &def;
    if (neg_ && neg_->interface_version >= 2 && neg_->create_instance) gInst = neg_->create_instance(gipa, app, wrapInstance, this);
    else { VkInstanceCreateInfo ci{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO}; ci.pApplicationInfo = app; gInst = wrapInstance(nullptr, &ci); }
    if (!gInst) { err = "vulkan"; return false; }
#define L(n) n = (PFN_vk##n)gipa(gInst, "vk" #n);
    VKI(L)
#undef L
    return true; }
  bool makeSurface() {
#ifdef __ANDROID__
    if (!nw_) return false; auto f = (PFN_vkCreateAndroidSurfaceKHR)gipa(gInst, "vkCreateAndroidSurfaceKHR"); VkAndroidSurfaceCreateInfoKHR ci{VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR, nullptr, 0, nw_}; return f(gInst, &ci, nullptr, &surf_) == VK_SUCCESS;
#else
    auto f = (PFN_vkCreateHeadlessSurfaceEXT)gipa(gInst, "vkCreateHeadlessSurfaceEXT"); VkHeadlessSurfaceCreateInfoEXT ci{VK_STRUCTURE_TYPE_HEADLESS_SURFACE_CREATE_INFO_EXT}; return f(gInst, &ci, nullptr, &surf_) == VK_SUCCESS;
#endif
  }
  bool makeDevice(std::string& err) {
    retro_vulkan_context c{}; bool ok = false; VkPhysicalDeviceFeatures none{}; const char* ext[] = {VK_KHR_SWAPCHAIN_EXTENSION_NAME};
    // The interface allows a null GPU here, but Azahar uses what it is given without choosing one itself.
    uint32_t gn = 1; VkPhysicalDevice first{}; EnumeratePhysicalDevices(gInst, &gn, &first); if (!first) { err = "vulkan"; return false; }
    if (neg_ && neg_->interface_version >= 2 && neg_->create_device2) ok = neg_->create_device2(&c, gInst, first, surf_, gipa, wrapDevice, this);
    if (!ok && neg_ && neg_->create_device) { c = {}; ok = neg_->create_device(&c, gInst, first, surf_, gipa, ext, 1, nullptr, 0, &none); }
    if (ok) { coreMadeDevice_ = true; gpu_ = c.gpu; dev_ = c.device; q_ = c.queue; qf_ = c.queue_family_index; pq_ = c.presentation_queue ? c.presentation_queue : q_; pqf_ = c.presentation_queue ? c.presentation_queue_family_index : qf_; }
    else { uint32_t n = 0; EnumeratePhysicalDevices(gInst, &n, nullptr); if (!n) { err = "vulkan"; return false; } std::vector<VkPhysicalDevice> g(n); EnumeratePhysicalDevices(gInst, &n, g.data()); gpu_ = g[0]; GetPhysicalDeviceQueueFamilyProperties(gpu_, &n, nullptr); std::vector<VkQueueFamilyProperties> qp(n); GetPhysicalDeviceQueueFamilyProperties(gpu_, &n, qp.data()); uint32_t want = VK_QUEUE_GRAPHICS_BIT | VK_QUEUE_COMPUTE_BIT; for (qf_ = 0; qf_ < n; qf_++) if ((qp[qf_].queueFlags & want) == want) break; if (qf_ == n) { err = "vulkan"; return false; } pqf_ = qf_;
      VkPhysicalDeviceFeatures feat{}; GetPhysicalDeviceFeatures(gpu_, &feat); feat.robustBufferAccess = VK_FALSE; float pr = 1; VkDeviceQueueCreateInfo qi{VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO, nullptr, 0, qf_, 1, &pr}; VkDeviceCreateInfo di{VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO}; di.queueCreateInfoCount = 1; di.pQueueCreateInfos = &qi; di.pEnabledFeatures = &feat; dev_ = wrapDevice(gpu_, nullptr, &di); if (!dev_) { err = "vulkan"; return false; } }
#define L(n) n = (PFN_vk##n)GetDeviceProcAddr(dev_, "vk" #n);
    VKD(L)
#undef L
    if (!coreMadeDevice_) { GetDeviceQueue(dev_, qf_, 0, &q_); pq_ = q_; }
    VkPhysicalDeviceProperties p; GetPhysicalDeviceProperties(gpu_, &p); char v[160]; snprintf(v, sizeof v, "%s / Vulkan %u.%u.%u / driver %x", p.deviceName, VK_VERSION_MAJOR(p.apiVersion), VK_VERSION_MINOR(p.apiVersion), VK_VERSION_PATCH(p.apiVersion), p.driverVersion); gpuName = v; nbLog("%s", v);
    for (auto& f : f_) { VkCommandPoolCreateInfo pi{VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO, nullptr, 0, qf_}; CreateCommandPool(dev_, &pi, nullptr, &f.pool); VkCommandBufferAllocateInfo ai{VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO, nullptr, f.pool, VK_COMMAND_BUFFER_LEVEL_PRIMARY, 1}; AllocateCommandBuffers(dev_, &ai, &f.cmd); VkFenceCreateInfo fi{VK_STRUCTURE_TYPE_FENCE_CREATE_INFO}; CreateFence(dev_, &fi, nullptr, &f.fence); VkSemaphoreCreateInfo si{VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO}; CreateSemaphore(dev_, &si, nullptr, &f.acquire); }
    VkSamplerCreateInfo sm{VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO}; sm.magFilter = sm.minFilter = VK_FILTER_LINEAR; sm.addressModeU = sm.addressModeV = sm.addressModeW = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE; CreateSampler(dev_, &sm, nullptr, &samp_);
    VkDescriptorSetLayoutBinding b{0, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1, VK_SHADER_STAGE_FRAGMENT_BIT, nullptr}; VkDescriptorSetLayoutCreateInfo li{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO, nullptr, 0, 1, &b}; CreateDescriptorSetLayout(dev_, &li, nullptr, &dsl_);
    VkDescriptorPoolSize ps{VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, N}; VkDescriptorPoolCreateInfo dpi{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO, nullptr, 0, N, 1, &ps}; CreateDescriptorPool(dev_, &dpi, nullptr, &dp_);
    for (auto& f : f_) { VkDescriptorSetAllocateInfo ai{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO, nullptr, dp_, 1, &dsl_}; AllocateDescriptorSets(dev_, &ai, &f.set); }
    VkPushConstantRange pr{VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT, 0, 80}; VkPipelineLayoutCreateInfo pli{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO, nullptr, 0, 1, &dsl_, 1, &pr}; CreatePipelineLayout(dev_, &pli, nullptr, &pl_);
    return true; }
  void makePipe() { if (pipe_) { DestroyPipeline(dev_, pipe_, nullptr); DestroyRenderPass(dev_, rp_, nullptr); }
    VkAttachmentDescription at{0, fmt_, VK_SAMPLE_COUNT_1_BIT, VK_ATTACHMENT_LOAD_OP_CLEAR, VK_ATTACHMENT_STORE_OP_STORE, VK_ATTACHMENT_LOAD_OP_DONT_CARE, VK_ATTACHMENT_STORE_OP_DONT_CARE, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_PRESENT_SRC_KHR}; VkAttachmentReference ar{0, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL}; VkSubpassDescription sp{}; sp.colorAttachmentCount = 1; sp.pColorAttachments = &ar;
    VkSubpassDependency dp{VK_SUBPASS_EXTERNAL, 0, VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT, VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT, 0, VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT, 0}; VkRenderPassCreateInfo ri{VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO, nullptr, 0, 1, &at, 1, &sp, 1, &dp}; CreateRenderPass(dev_, &ri, nullptr, &rp_);
    auto mod = [&](const uint32_t* c, size_t n) { VkShaderModuleCreateInfo i{VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO, nullptr, 0, n, c}; VkShaderModule m; CreateShaderModule(dev_, &i, nullptr, &m); return m; }; VkShaderModule vm = mod(present_vert_spv, sizeof present_vert_spv), fm = mod(present_frag_spv, sizeof present_frag_spv);
    VkPipelineShaderStageCreateInfo ss[2] = {{VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO, nullptr, 0, VK_SHADER_STAGE_VERTEX_BIT, vm, "main", nullptr}, {VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO, nullptr, 0, VK_SHADER_STAGE_FRAGMENT_BIT, fm, "main", nullptr}};
    VkPipelineVertexInputStateCreateInfo vi{VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO}; VkPipelineInputAssemblyStateCreateInfo ia{VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO, nullptr, 0, VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP, VK_FALSE}; VkPipelineViewportStateCreateInfo vp{VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO, nullptr, 0, 1, nullptr, 1, nullptr}; VkPipelineRasterizationStateCreateInfo rs{VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO}; rs.lineWidth = 1; VkPipelineMultisampleStateCreateInfo ms{VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO}; ms.rasterizationSamples = VK_SAMPLE_COUNT_1_BIT; VkPipelineColorBlendAttachmentState ba{}; ba.colorWriteMask = 15; VkPipelineColorBlendStateCreateInfo bs{VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO}; bs.attachmentCount = 1; bs.pAttachments = &ba; VkDynamicState dy[] = {VK_DYNAMIC_STATE_VIEWPORT, VK_DYNAMIC_STATE_SCISSOR}; VkPipelineDynamicStateCreateInfo ds{VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO, nullptr, 0, 2, dy};
    VkGraphicsPipelineCreateInfo pi{VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO}; pi.stageCount = 2; pi.pStages = ss; pi.pVertexInputState = &vi; pi.pInputAssemblyState = &ia; pi.pViewportState = &vp; pi.pRasterizationState = &rs; pi.pMultisampleState = &ms; pi.pColorBlendState = &bs; pi.pDynamicState = &ds; pi.layout = pl_; pi.renderPass = rp_; CreateGraphicsPipelines(dev_, VK_NULL_HANDLE, 1, &pi, nullptr, &pipe_); DestroyShaderModule(dev_, vm, nullptr); DestroyShaderModule(dev_, fm, nullptr); }
  void dropImages() { for (auto& i : im_) { DestroyFramebuffer(dev_, i.fb, nullptr); DestroyImageView(dev_, i.view, nullptr); DestroySemaphore(dev_, i.done, nullptr); } im_.clear(); }
  void idle() { std::lock_guard<std::mutex> l(qm_); DeviceWaitIdle(dev_); }
  void makeSwap() { dirty_ = false; if (!surf_ || !dev_) return; idle(); dropImages(); VkSurfaceCapabilitiesKHR cp{}; if (GetPhysicalDeviceSurfaceCapabilitiesKHR(gpu_, surf_, &cp)) return;
    ext_ = cp.currentExtent; if (ext_.width == UINT32_MAX) ext_ = {(uint32_t)w_, (uint32_t)h_}; if (!ext_.width || !ext_.height) return;
    // The compositor rotates for us (identity), which keeps the layout maths identical to GL.
    uint32_t n = 0; GetPhysicalDeviceSurfaceFormatsKHR(gpu_, surf_, &n, nullptr); std::vector<VkSurfaceFormatKHR> fs(n); GetPhysicalDeviceSurfaceFormatsKHR(gpu_, surf_, &n, fs.data()); if (fs.empty()) return; VkSurfaceFormatKHR pick = fs[0]; for (auto& x : fs) if (x.format == VK_FORMAT_R8G8B8A8_UNORM || x.format == VK_FORMAT_B8G8R8A8_UNORM) { pick = x; break; }
    uint32_t cnt = std::max(3u, cp.minImageCount); if (cp.maxImageCount) cnt = std::min(cnt, cp.maxImageCount); VkSwapchainKHR old = sc_;
    VkSwapchainCreateInfoKHR ci{VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR}; ci.surface = surf_; ci.minImageCount = cnt; ci.imageFormat = pick.format; ci.imageColorSpace = pick.colorSpace; ci.imageExtent = ext_; ci.imageArrayLayers = 1; ci.imageUsage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT | (cap_ ? VK_IMAGE_USAGE_TRANSFER_SRC_BIT : 0); uint32_t fam[] = {qf_, pqf_}; if (qf_ != pqf_) { ci.imageSharingMode = VK_SHARING_MODE_CONCURRENT; ci.queueFamilyIndexCount = 2; ci.pQueueFamilyIndices = fam; }
    ci.preTransform = (cp.supportedTransforms & VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR) ? VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR : cp.currentTransform; ci.compositeAlpha = (cp.supportedCompositeAlpha & VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR) ? VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR : VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR; ci.presentMode = VK_PRESENT_MODE_FIFO_KHR; ci.clipped = VK_TRUE; ci.oldSwapchain = old;
    sc_ = VK_NULL_HANDLE; VkResult r = CreateSwapchainKHR(dev_, &ci, nullptr, &sc_); if (old) DestroySwapchainKHR(dev_, old, nullptr); if (r) { nbLog("swapchain %d", r); sc_ = VK_NULL_HANDLE; return; }
    if (fmt_ != pick.format) { fmt_ = pick.format; makePipe(); }
    GetSwapchainImagesKHR(dev_, sc_, &n, nullptr); std::vector<VkImage> is(n); GetSwapchainImagesKHR(dev_, sc_, &n, is.data()); im_.resize(n);
    for (uint32_t i = 0; i < n; i++) { im_[i].img = is[i]; VkImageViewCreateInfo vi{VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO, nullptr, 0, is[i], VK_IMAGE_VIEW_TYPE_2D, fmt_, {}, {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1}}; CreateImageView(dev_, &vi, nullptr, &im_[i].view); VkFramebufferCreateInfo fi{VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO, nullptr, 0, rp_, 1, &im_[i].view, ext_.width, ext_.height, 1}; CreateFramebuffer(dev_, &fi, nullptr, &im_[i].fb); VkSemaphoreCreateInfo si{VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO}; CreateSemaphore(dev_, &si, nullptr, &im_[i].done); }
    nbLog("swapchain %ux%u images %u", ext_.width, ext_.height, n); }
  void dropSurface() { if (dev_) { idle(); dropImages(); if (sc_) DestroySwapchainKHR(dev_, sc_, nullptr); } sc_ = VK_NULL_HANDLE; if (surf_) DestroySurfaceKHR(gInst, surf_, nullptr); surf_ = VK_NULL_HANDLE; }
  void setWindow(NBWindow* nw, int w, int h) override { w_ = w; h_ = h; if (nw == nw_ && surf_) { dirty_ = true; return; } dropSurface();
#ifdef __ANDROID__
    if (nw_) ANativeWindow_release(nw_); nw_ = nw; if (!nw_) return;
#endif
    if (dev_ && makeSurface()) makeSwap(); }
  bool attachCore(retro_hw_render_callback* cb, unsigned, unsigned, std::string& err) override { cb_ = cb; cap_ = getenv("NB_CAPTURE") != nullptr; if (!surf_ && !makeSurface()) { err = "surface"; return false; } if (!makeDevice(err)) return false; makeSwap();
    if_.interface_type = RETRO_HW_RENDER_INTERFACE_VULKAN; if_.interface_version = RETRO_HW_RENDER_INTERFACE_VULKAN_VERSION; if_.handle = this; if_.instance = gInst; if_.gpu = gpu_; if_.device = dev_; if_.get_device_proc_addr = GetDeviceProcAddr; if_.get_instance_proc_addr = gipa; if_.queue = q_; if_.queue_index = qf_; if_.set_image = sSetImage; if_.get_sync_index = sIdx; if_.get_sync_index_mask = sMask; if_.set_command_buffers = sCmds; if_.wait_sync_index = sWait; if_.lock_queue = sLock; if_.unlock_queue = sUnlock; if_.set_signal_semaphore = sSig;
    cb_->context_reset(); return true; }
  const void* hwInterface() override { return dev_ ? &if_ : nullptr; }
  void beginFrame() override { if (!dev_ || dead_) return; idx_ = (idx_ + 1) % N; waitFrame(idx_); }
  void present(const SoftFrame*, bool hw, unsigned w, unsigned h, bool draw) override {
    if (!dev_ || dead_) return; Frame& f = f_[idx_]; bool show = hw && draw && haveImg_ && surf_; uint32_t img = 0;
    if (show && (dirty_ || !sc_)) makeSwap(); if (!sc_) show = false;
    int64_t t = nowNs(); if (show) { VkResult r = AcquireNextImageKHR(dev_, sc_, 1000000000ull, f.acquire, VK_NULL_HANDLE, &img); if (r == VK_ERROR_OUT_OF_DATE_KHR) { makeSwap(); show = sc_ && AcquireNextImageKHR(dev_, sc_, 1000000000ull, f.acquire, VK_NULL_HANDLE, &img) >= 0; } else if (r == VK_SUBOPTIMAL_KHR) {} else if (r) { if (r == VK_ERROR_DEVICE_LOST) lost(r); show = false; } }
    shownNs += nowNs() - t;
    auto &ws = subWait_, &sg = subSig_; auto& st = subStage_; auto& cb = subCmd_; ws.assign(waits_.begin(), waits_.end()); st.assign(ws.size(), VK_PIPELINE_STAGE_ALL_COMMANDS_BIT); cb.assign(cmds_.begin(), cmds_.end()); sg.clear(); if (sig_) sg.push_back(sig_);
    if (show) { ws.push_back(f.acquire); st.push_back(VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT); record(f, img, w, h); cb.push_back(f.cmd); sg.push_back(im_[img].done); }
    waits_.clear(); cmds_.clear(); sig_ = VK_NULL_HANDLE; if (cb.empty() && ws.empty() && sg.empty()) return;
    VkSubmitInfo si{VK_STRUCTURE_TYPE_SUBMIT_INFO, nullptr, (uint32_t)ws.size(), ws.data(), st.data(), (uint32_t)cb.size(), cb.data(), (uint32_t)sg.size(), sg.data()}; std::lock_guard<std::mutex> l(qm_); VkResult r = QueueSubmit(q_, 1, &si, f.fence); if (r) { lost(r); return; } f.pending = true;
    if (show) { lastImg_ = (int)img; VkPresentInfoKHR pi{VK_STRUCTURE_TYPE_PRESENT_INFO_KHR, nullptr, 1, &im_[img].done, 1, &sc_, &img, nullptr}; t = nowNs(); r = QueuePresentKHR(pq_, &pi); shownNs += nowNs() - t; if (r == VK_ERROR_OUT_OF_DATE_KHR) dirty_ = true; else if (r == VK_ERROR_DEVICE_LOST) lost(r); } }
  void record(Frame& f, uint32_t img, unsigned w, unsigned h) { ResetCommandPool(dev_, f.pool, 0); VkCommandBufferBeginInfo bi{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO, nullptr, VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT, nullptr}; BeginCommandBuffer(f.cmd, &bi);
    if (srcQf_ != VK_QUEUE_FAMILY_IGNORED && srcQf_ != qf_) { VkImageMemoryBarrier b{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER, nullptr, 0, VK_ACCESS_SHADER_READ_BIT, cur_.image_layout, cur_.image_layout, srcQf_, qf_, cur_.create_info.image, cur_.create_info.subresourceRange}; CmdPipelineBarrier(f.cmd, VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT, 0, 0, nullptr, 0, nullptr, 1, &b); }
    VkDescriptorImageInfo ii{samp_, cur_.image_view, cur_.image_layout}; VkWriteDescriptorSet wd{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET, nullptr, f.set, 0, 0, 1, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, &ii, nullptr, nullptr}; UpdateDescriptorSets(dev_, 1, &wd, 0, nullptr);
    VkClearValue cv{}; cv.color.float32[3] = 1; VkRenderPassBeginInfo rb{VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO, nullptr, rp_, im_[img].fb, {{0, 0}, ext_}, 1, &cv}; CmdBeginRenderPass(f.cmd, &rb, VK_SUBPASS_CONTENTS_INLINE); CmdBindPipeline(f.cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, pipe_); VkViewport vp{0, 0, (float)ext_.width, (float)ext_.height, 0, 1}; VkRect2D sc{{0, 0}, ext_}; CmdSetViewport(f.cmd, 0, 1, &vp); CmdSetScissor(f.cmd, 0, 1, &sc); CmdBindDescriptorSets(f.cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, pl_, 0, 1, &f.set, 0, nullptr);
    float W = (float)ext_.width, H = (float)ext_.height; Rect r = layout.fit((int)W, (int)H); struct { float rect[4], uv[4], src[4], dst[4]; int mode[4]; } pc = {{r.x0 / W * 2 - 1, r.y0 / H * 2 - 1, r.x1 / W * 2 - 1, r.y1 / H * 2 - 1}, {0, 0, 1, 1}, {(float)w, (float)h, (float)w, (float)h}, {r.x1 - r.x0, r.y1 - r.y0, 0, 0}, {filter, (4 - layout.rotation) & 3, 0, 0}};
    CmdPushConstants(f.cmd, pl_, VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT, 0, 80, &pc); CmdDraw(f.cmd, 4, 1, 0, 0); CmdEndRenderPass(f.cmd); if (cap_) copyOut(f.cmd, im_[img].img); EndCommandBuffer(f.cmd); }
  void copyOut(VkCommandBuffer c, VkImage im) { if (!capB_) { VkBufferCreateInfo bi{VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO}; bi.size = (VkDeviceSize)ext_.width * ext_.height * 4; bi.usage = VK_BUFFER_USAGE_TRANSFER_DST_BIT; CreateBuffer(dev_, &bi, nullptr, &capB_); VkMemoryRequirements mr; GetBufferMemoryRequirements(dev_, capB_, &mr); VkPhysicalDeviceMemoryProperties mp; GetPhysicalDeviceMemoryProperties(gpu_, &mp); uint32_t t = 0; for (; t < mp.memoryTypeCount; t++) if ((mr.memoryTypeBits >> t & 1) && (mp.memoryTypes[t].propertyFlags & 6) == 6) break; VkMemoryAllocateInfo ai{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO, nullptr, mr.size, t}; AllocateMemory(dev_, &ai, nullptr, &capM_); BindBufferMemory(dev_, capB_, capM_, 0); }
    VkImageMemoryBarrier b{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER, nullptr, VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT, VK_ACCESS_TRANSFER_READ_BIT, VK_IMAGE_LAYOUT_PRESENT_SRC_KHR, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, qf_, qf_, im, {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1}}; CmdPipelineBarrier(c, VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT, 0, 0, nullptr, 0, nullptr, 1, &b); VkBufferImageCopy r{0, 0, 0, {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1}, {0, 0, 0}, {ext_.width, ext_.height, 1}}; CmdCopyImageToBuffer(c, im, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, capB_, 1, &r); std::swap(b.oldLayout, b.newLayout); std::swap(b.srcAccessMask, b.dstAccessMask); CmdPipelineBarrier(c, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, 0, 0, nullptr, 0, nullptr, 1, &b); }
  bool capture(std::vector<uint8_t>& o, int& w, int& h) override { if (!capM_) return false; idle(); void* p; MapMemory(dev_, capM_, 0, VK_WHOLE_SIZE, 0, &p); w = ext_.width; h = ext_.height; o.assign((uint8_t*)p, (uint8_t*)p + (size_t)w * h * 4); if (fmt_ == VK_FORMAT_B8G8R8A8_UNORM) for (size_t i = 0; i < o.size(); i += 4) std::swap(o[i], o[i + 2]); return true; }
  void detachCore() override { if (dev_ && !dead_) idle(); if (cb_ && cb_->context_destroy) cb_->context_destroy(); cb_ = nullptr; }
  ~VkVideo() override { if (dev_) { if (!dead_) { dropSurface(); for (auto& f : f_) { DestroyCommandPool(dev_, f.pool, nullptr); DestroyFence(dev_, f.fence, nullptr); DestroySemaphore(dev_, f.acquire, nullptr); } if (pipe_) DestroyPipeline(dev_, pipe_, nullptr); if (rp_) DestroyRenderPass(dev_, rp_, nullptr); DestroyPipelineLayout(dev_, pl_, nullptr); DestroyDescriptorPool(dev_, dp_, nullptr); DestroyDescriptorSetLayout(dev_, dsl_, nullptr); DestroySampler(dev_, samp_, nullptr); if (coreMadeDevice_ && neg_->destroy_device) neg_->destroy_device(); DestroyDevice(dev_, nullptr); DestroyInstance(gInst, nullptr); } }
#ifdef __ANDROID__
    if (cfg_.gpuTurbo) adrenotools_set_turbo(false); if (nw_) ANativeWindow_release(nw_);
#endif
  }
};
Video* makeVkVideo(const retro_hw_render_context_negotiation_interface* n) { return new VkVideo(n); }
