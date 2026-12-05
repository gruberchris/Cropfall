package org.chrisgruber.cropfall.client.graphics;

import static org.lwjgl.glfw.GLFW.glfwGetFramebufferSize;
import static org.lwjgl.glfw.GLFWVulkan.glfwCreateWindowSurface;
import static org.lwjgl.glfw.GLFWVulkan.glfwGetRequiredInstanceExtensions;
import static org.lwjgl.system.MemoryUtil.NULL;
import static org.lwjgl.vulkan.KHRPortabilityEnumeration.VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR;
import static org.lwjgl.vulkan.KHRSurface.VK_COLOR_SPACE_SRGB_NONLINEAR_KHR;
import static org.lwjgl.vulkan.KHRSurface.VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR;
import static org.lwjgl.vulkan.KHRSurface.VK_PRESENT_MODE_FIFO_KHR;
import static org.lwjgl.vulkan.KHRSurface.VK_PRESENT_MODE_MAILBOX_KHR;
import static org.lwjgl.vulkan.KHRSurface.vkDestroySurfaceKHR;
import static org.lwjgl.vulkan.KHRSurface.vkGetPhysicalDeviceSurfaceCapabilitiesKHR;
import static org.lwjgl.vulkan.KHRSurface.vkGetPhysicalDeviceSurfaceFormatsKHR;
import static org.lwjgl.vulkan.KHRSurface.vkGetPhysicalDeviceSurfacePresentModesKHR;
import static org.lwjgl.vulkan.KHRSurface.vkGetPhysicalDeviceSurfaceSupportKHR;
import static org.lwjgl.vulkan.KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR;
import static org.lwjgl.vulkan.KHRSwapchain.VK_STRUCTURE_TYPE_PRESENT_INFO_KHR;
import static org.lwjgl.vulkan.KHRSwapchain.VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR;
import static org.lwjgl.vulkan.KHRSwapchain.VK_SUBOPTIMAL_KHR;
import static org.lwjgl.vulkan.KHRSwapchain.vkAcquireNextImageKHR;
import static org.lwjgl.vulkan.KHRSwapchain.vkCreateSwapchainKHR;
import static org.lwjgl.vulkan.KHRSwapchain.vkDestroySwapchainKHR;
import static org.lwjgl.vulkan.KHRSwapchain.vkGetSwapchainImagesKHR;
import static org.lwjgl.vulkan.KHRSwapchain.vkQueuePresentKHR;
import static org.lwjgl.vulkan.VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
import static org.lwjgl.vulkan.VK10.VK_ACCESS_TRANSFER_READ_BIT;
import static org.lwjgl.vulkan.VK10.VK_ACCESS_TRANSFER_WRITE_BIT;
import static org.lwjgl.vulkan.VK10.VK_ATTACHMENT_LOAD_OP_CLEAR;
import static org.lwjgl.vulkan.VK10.VK_ATTACHMENT_LOAD_OP_DONT_CARE;
import static org.lwjgl.vulkan.VK10.VK_ATTACHMENT_STORE_OP_DONT_CARE;
import static org.lwjgl.vulkan.VK10.VK_ATTACHMENT_STORE_OP_STORE;
import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_INDEX_BUFFER_BIT;
import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_TRANSFER_DST_BIT;
import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_VERTEX_BUFFER_BIT;
import static org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_A_BIT;
import static org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_B_BIT;
import static org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_G_BIT;
import static org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_R_BIT;
import static org.lwjgl.vulkan.VK10.VK_COMMAND_BUFFER_LEVEL_PRIMARY;
import static org.lwjgl.vulkan.VK10.VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
import static org.lwjgl.vulkan.VK10.VK_COMPARE_OP_LESS_OR_EQUAL;
import static org.lwjgl.vulkan.VK10.VK_CULL_MODE_NONE;
import static org.lwjgl.vulkan.VK10.VK_DEPENDENCY_BY_REGION_BIT;
import static org.lwjgl.vulkan.VK10.VK_DYNAMIC_STATE_SCISSOR;
import static org.lwjgl.vulkan.VK10.VK_DYNAMIC_STATE_VIEWPORT;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_B8G8R8A8_SRGB;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_D16_UNORM;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_D24_UNORM_S8_UINT;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_D32_SFLOAT;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_R32G32B32_SFLOAT;
import static org.lwjgl.vulkan.VK10.VK_FRONT_FACE_COUNTER_CLOCKWISE;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_ASPECT_COLOR_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_ASPECT_DEPTH_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_UNDEFINED;
import static org.lwjgl.vulkan.KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_TILING_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_TYPE_2D;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_VIEW_TYPE_2D;
import static org.lwjgl.vulkan.VK10.VK_INDEX_TYPE_UINT32;
import static org.lwjgl.vulkan.VK10.VK_MAKE_VERSION;
import static org.lwjgl.vulkan.VK10.VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT;
import static org.lwjgl.vulkan.VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
import static org.lwjgl.vulkan.VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT;
import static org.lwjgl.vulkan.VK10.VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_BIND_POINT_GRAPHICS;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_TRANSFER_BIT;
import static org.lwjgl.vulkan.VK10.VK_POLYGON_MODE_FILL;
import static org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;
import static org.lwjgl.vulkan.VK10.VK_QUEUE_GRAPHICS_BIT;
import static org.lwjgl.vulkan.VK10.VK_SAMPLE_COUNT_1_BIT;
import static org.lwjgl.vulkan.VK10.VK_SHADER_STAGE_FRAGMENT_BIT;
import static org.lwjgl.vulkan.VK10.VK_SHADER_STAGE_VERTEX_BIT;
import static org.lwjgl.vulkan.VK10.VK_SHARING_MODE_CONCURRENT;
import static org.lwjgl.vulkan.VK10.VK_SHARING_MODE_EXCLUSIVE;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_APPLICATION_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_FENCE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_QUEUE_FAMILY_IGNORED;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_WHOLE_SIZE;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_DEPTH_STENCIL_STATE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_SUBMIT_INFO;
import static org.lwjgl.vulkan.VK10.VK_SUBPASS_CONTENTS_INLINE;
import static org.lwjgl.vulkan.VK10.VK_SUBPASS_EXTERNAL;
import static org.lwjgl.vulkan.VK10.VK_SUCCESS;
import static org.lwjgl.vulkan.VK10.vkAllocateCommandBuffers;
import static org.lwjgl.vulkan.VK10.vkAllocateMemory;
import static org.lwjgl.vulkan.VK10.vkBeginCommandBuffer;
import static org.lwjgl.vulkan.VK10.vkBindBufferMemory;
import static org.lwjgl.vulkan.VK10.vkBindImageMemory;
import static org.lwjgl.vulkan.VK10.vkCmdBeginRenderPass;
import static org.lwjgl.vulkan.VK10.vkCmdBindIndexBuffer;
import static org.lwjgl.vulkan.VK10.vkCmdClearColorImage;
import static org.lwjgl.vulkan.VK10.vkCmdCopyImageToBuffer;
import static org.lwjgl.vulkan.VK10.vkCmdDraw;
import static org.lwjgl.vulkan.VK10.vkCmdFillBuffer;
import static org.lwjgl.vulkan.VK10.vkCmdPipelineBarrier;
import static org.lwjgl.vulkan.VK10.vkCmdBindPipeline;
import static org.lwjgl.vulkan.VK10.vkCmdBindVertexBuffers;
import static org.lwjgl.vulkan.VK10.vkCmdDrawIndexed;
import static org.lwjgl.vulkan.VK10.vkCmdEndRenderPass;
import static org.lwjgl.vulkan.VK10.vkCmdPushConstants;
import static org.lwjgl.vulkan.VK10.vkCmdSetScissor;
import static org.lwjgl.vulkan.VK10.vkCmdSetViewport;
import static org.lwjgl.vulkan.VK10.vkCreateBuffer;
import static org.lwjgl.vulkan.VK10.vkCreateCommandPool;
import static org.lwjgl.vulkan.VK10.vkCreateDevice;
import static org.lwjgl.vulkan.VK10.vkCreateFence;
import static org.lwjgl.vulkan.VK10.vkCreateFramebuffer;
import static org.lwjgl.vulkan.VK10.vkCreateGraphicsPipelines;
import static org.lwjgl.vulkan.VK10.vkCreateImage;
import static org.lwjgl.vulkan.VK10.vkCreateImageView;
import static org.lwjgl.vulkan.VK10.vkCreateInstance;
import static org.lwjgl.vulkan.VK10.vkCreatePipelineLayout;
import static org.lwjgl.vulkan.VK10.vkCreateRenderPass;
import static org.lwjgl.vulkan.VK10.vkCreateSemaphore;
import static org.lwjgl.vulkan.VK10.vkCreateShaderModule;
import static org.lwjgl.vulkan.VK10.vkDestroyBuffer;
import static org.lwjgl.vulkan.VK10.vkDestroyCommandPool;
import static org.lwjgl.vulkan.VK10.vkDestroyDevice;
import static org.lwjgl.vulkan.VK10.vkDestroyFence;
import static org.lwjgl.vulkan.VK10.vkDestroyFramebuffer;
import static org.lwjgl.vulkan.VK10.vkDestroyImage;
import static org.lwjgl.vulkan.VK10.vkDestroyImageView;
import static org.lwjgl.vulkan.VK10.vkDestroyInstance;
import static org.lwjgl.vulkan.VK10.vkDestroyPipeline;
import static org.lwjgl.vulkan.VK10.vkDestroyPipelineLayout;
import static org.lwjgl.vulkan.VK10.vkDestroyRenderPass;
import static org.lwjgl.vulkan.VK10.vkDestroySemaphore;
import static org.lwjgl.vulkan.VK10.vkDestroyShaderModule;
import static org.lwjgl.vulkan.VK10.vkDeviceWaitIdle;
import static org.lwjgl.vulkan.VK10.vkEndCommandBuffer;
import static org.lwjgl.vulkan.VK10.vkEnumerateDeviceExtensionProperties;
import static org.lwjgl.vulkan.VK10.vkEnumerateInstanceExtensionProperties;
import static org.lwjgl.vulkan.VK10.vkEnumerateInstanceLayerProperties;
import static org.lwjgl.vulkan.VK10.vkEnumeratePhysicalDevices;
import static org.lwjgl.vulkan.VK10.vkFreeCommandBuffers;
import static org.lwjgl.vulkan.VK10.vkFreeMemory;
import static org.lwjgl.vulkan.VK10.vkGetBufferMemoryRequirements;
import static org.lwjgl.vulkan.VK10.vkGetDeviceQueue;
import static org.lwjgl.vulkan.VK10.vkGetImageMemoryRequirements;
import static org.lwjgl.vulkan.VK10.vkGetPhysicalDeviceFeatures;
import static org.lwjgl.vulkan.VK10.vkGetPhysicalDeviceFormatProperties;
import static org.lwjgl.vulkan.VK10.vkGetPhysicalDeviceMemoryProperties;
import static org.lwjgl.vulkan.VK10.vkGetPhysicalDeviceProperties;
import static org.lwjgl.vulkan.VK10.vkGetPhysicalDeviceQueueFamilyProperties;
import static org.lwjgl.vulkan.VK10.vkMapMemory;
import static org.lwjgl.vulkan.VK10.vkQueueSubmit;
import static org.lwjgl.vulkan.VK10.vkQueueWaitIdle;
import static org.lwjgl.vulkan.VK10.vkResetCommandBuffer;
import static org.lwjgl.vulkan.VK10.vkResetFences;
import static org.lwjgl.vulkan.VK10.vkUnmapMemory;
import static org.lwjgl.vulkan.VK10.vkWaitForFences;
import static org.lwjgl.vulkan.VK13.VK_API_VERSION_1_3;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.chrisgruber.cropfall.common.sim.FarmState;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.PointerBuffer;
import org.lwjgl.stb.STBImageWrite;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VkBufferImageCopy;
import org.lwjgl.vulkan.VkImageMemoryBarrier;
import org.lwjgl.vulkan.VkAllocationCallbacks;
import org.lwjgl.vulkan.VkApplicationInfo;
import org.lwjgl.vulkan.VkAttachmentDescription;
import org.lwjgl.vulkan.VkAttachmentReference;
import org.lwjgl.vulkan.VkBufferCreateInfo;
import org.lwjgl.vulkan.VkClearValue;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkCommandBufferAllocateInfo;
import org.lwjgl.vulkan.VkCommandBufferBeginInfo;
import org.lwjgl.vulkan.VkCommandPoolCreateInfo;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkDeviceCreateInfo;
import org.lwjgl.vulkan.VkDeviceQueueCreateInfo;
import org.lwjgl.vulkan.VkExtent2D;
import org.lwjgl.vulkan.VkExtensionProperties;
import org.lwjgl.vulkan.VkFenceCreateInfo;
import org.lwjgl.vulkan.VkFormatProperties;
import org.lwjgl.vulkan.VkFramebufferCreateInfo;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.lwjgl.vulkan.VkImageCreateInfo;
import org.lwjgl.vulkan.VkImageViewCreateInfo;
import org.lwjgl.vulkan.VkInstance;
import org.lwjgl.vulkan.VkInstanceCreateInfo;
import org.lwjgl.vulkan.VkMemoryAllocateInfo;
import org.lwjgl.vulkan.VkMemoryRequirements;
import org.lwjgl.vulkan.VkOffset2D;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceFeatures;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties;
import org.lwjgl.vulkan.VkPhysicalDeviceProperties;
import org.lwjgl.vulkan.VkPipelineColorBlendAttachmentState;
import org.lwjgl.vulkan.VkPipelineColorBlendStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineDepthStencilStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineDynamicStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineInputAssemblyStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo;
import org.lwjgl.vulkan.VkPipelineMultisampleStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineRasterizationStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineShaderStageCreateInfo;
import org.lwjgl.vulkan.VkPipelineVertexInputStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineViewportStateCreateInfo;
import org.lwjgl.vulkan.VkPresentInfoKHR;
import org.lwjgl.vulkan.VkPushConstantRange;
import org.lwjgl.vulkan.VkQueue;
import org.lwjgl.vulkan.VkQueueFamilyProperties;
import org.lwjgl.vulkan.VkRect2D;
import org.lwjgl.vulkan.VkRenderPassBeginInfo;
import org.lwjgl.vulkan.VkRenderPassCreateInfo;
import org.lwjgl.vulkan.VkSemaphoreCreateInfo;
import org.lwjgl.vulkan.VkShaderModuleCreateInfo;
import org.lwjgl.vulkan.VkSubmitInfo;
import org.lwjgl.vulkan.VkSubpassDependency;
import org.lwjgl.vulkan.VkSubpassDescription;
import org.lwjgl.vulkan.VkSurfaceCapabilitiesKHR;
import org.lwjgl.vulkan.VkSurfaceFormatKHR;
import org.lwjgl.vulkan.VkSwapchainCreateInfoKHR;
import org.lwjgl.vulkan.VkVertexInputAttributeDescription;
import org.lwjgl.vulkan.VkVertexInputBindingDescription;
import org.lwjgl.vulkan.VkViewport;
import org.chrisgruber.cropfall.client.engine.InputState;
import org.chrisgruber.cropfall.client.ui.HudBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Full Vulkan renderer: instance, device, swapchain, render pass, three pipelines sharing
 * one mesh upload (sky background + 3D scene + 2D HUD), fixed-size host-visible mesh
 * buffers, 2-frames-in-flight sync. No validation layers wired (use external
 * VK_LOADER_LAYERS_ENABLE); zero Vulkan errors is the gate.
 */
public final class VulkanRenderer implements Renderer {
    private static final Logger log = LoggerFactory.getLogger(VulkanRenderer.class);
    private static final String PORTABILITY_INSTANCE_EXT = "VK_KHR_portability_enumeration";
    private static final String PORTABILITY_SUBSET_EXT = "VK_KHR_portability_subset";
    private static final String SWAPCHAIN_EXT = "VK_KHR_swapchain";
    private static final int MAX_FRAMES_IN_FLIGHT = 2;
    /** Scene/HUD push block: mat4 mvp + sunDir + sunColor + ambient + windTime = 128 B.
     *  Vulkan guarantees maxPushConstantSize >= 128; createPipeline() verifies the device value. */
    private static final int SCENE_PUSH_BYTES = 128;
    /** Sky pass push block: invViewProj + sunDir + horizonColor + zenithColor = 112 B. */
    private static final int SKY_PUSH_BYTES = 112;
    private static final long UINT64_MAX = ~0L;
    private static final int VERTEX_FLOATS = FarmMeshBuilder.VERTEX_FLOATS;
    /**
     * Fixed mesh buffers sized from the shared worst-case budgets: scene (skirt + every plot at
     * QUADS_PER_PLOT on a MAX_FARM_SIZE farm + full effect pool) plus the HUD budget. The old
     * 32-quads-per-plot figure predated the rich crop models and would have overflowed on a fully
     * cultivated max-size farm; uploadCombinedMesh tripwires any breach with exact numbers.
     */
    private static final long MAX_MESH_QUADS = FarmMeshBuilder.MAX_SCENE_QUADS + HudBuilder.MAX_HUD_QUADS;
    /** Package-private for tests: FarmMeshBuilderTest pins these against the shared budgets. */
    static final long VERTEX_BUFFER_SIZE = MAX_MESH_QUADS * 4L * VERTEX_FLOATS * Float.BYTES;
    static final long INDEX_BUFFER_SIZE = MAX_MESH_QUADS * 6L * Integer.BYTES;

    private long window;
    private VkInstance instance;
    private long surface = NULL;
    private VkPhysicalDevice physicalDevice;
    private VkDevice device;
    private VkQueue graphicsQueue;
    private VkQueue presentQueue;
    private int graphicsFamily;
    private int presentFamily;

    private long swapchain = NULL;
    private long[] swapchainImages = new long[0];
    private int swapchainFormat;
    private int swapchainW;
    private int swapchainH;
    private long[] imageViews = new long[0];
    private long renderPass = NULL;
    private int depthFormat;
    private long depthImage = NULL;
    private long depthMemory = NULL;
    private long depthView = NULL;
    private long[] framebuffers = new long[0];
    private long pipelineLayout = NULL;
    private long graphicsPipeline = NULL;
    private long hudPipeline = NULL;
    private long skyPipelineLayout = NULL;
    private long skyPipeline = NULL;
    /** Monotonic anchor for the wind-sway clock (seconds since start, fed via push constants). */
    private long renderStartNanos;
    /** Smoothed yaw of the sky dome (tracks sun/moon azimuth); NaN until first frame. */
    private float skyDomeYaw = Float.NaN;
    private long skyDomeYawNanos;

    private long vertexBuffer = NULL;
    private long vertexMemory = NULL;
    private long indexBuffer = NULL;
    private long indexMemory = NULL;
    private int indexCount = 0;
    private int indexCount3D = 0;
    private int indexCountHud = 0;
    private long lastMeshVersion = -1;
    private int lastSelX = Integer.MIN_VALUE;
    private int lastSelZ = Integer.MIN_VALUE;

    private long commandPool = NULL;
    private VkCommandBuffer[] commandBuffers = new VkCommandBuffer[0];
    private final long[] imageAvailable = new long[MAX_FRAMES_IN_FLIGHT];
    private final long[] renderFinished = new long[MAX_FRAMES_IN_FLIGHT];
    private final long[] inFlight = new long[MAX_FRAMES_IN_FLIGHT];
    private int currentFrame = 0;
    private volatile boolean framebufferResized = false;
    private boolean screenshotSupported = false;

    // Screenshot (visual-regression aid): copy presented image to host + write PNG.
    private String screenshotPath;
    private long screenshotBuffer = NULL;
    private long screenshotMemory = NULL;
    private int shotW;
    private int shotH;
    private int renderCalls = 0;
    private boolean screenshotDone = false;

    @Override
    public void requestScreenshot(String path) {
        this.screenshotPath = path;
    }

    @Override
    public void init(long windowHandle) throws Exception {
        this.window = windowHandle;
        windowForExtent = windowHandle;
        renderStartNanos = System.nanoTime();
        createInstance();
        createSurface();
        pickPhysicalDevice();
        createLogicalDevice();
        createSwapchainObjects();
        createPipeline();
        createMeshBuffers();
        createCommandPoolAndBuffers();
        createSyncObjects();
        log.info("Vulkan renderer ready: {}x{} swapchain, {} image(s)", swapchainW, swapchainH, swapchainImages.length);
    }

    // ---- init stages ----

    private void createInstance() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer required = glfwGetRequiredInstanceExtensions();
            if (required == null) throw new IllegalStateException("Vulkan not supported (required extensions NULL)");
            Set<String> available = new HashSet<>();
            IntBuffer pCount = stack.mallocInt(1);
            check(vkEnumerateInstanceExtensionProperties((String) null, pCount, null), "enumerate instance ext count");
            VkExtensionProperties.Buffer props = VkExtensionProperties.malloc(pCount.get(0), stack);
            check(vkEnumerateInstanceExtensionProperties((String) null, pCount, props), "enumerate instance ext");
            for (int i = 0; i < props.capacity(); i++) available.add(props.get(i).extensionNameString());

            List<String> enabled = new ArrayList<>();
            for (int i = 0; i < required.capacity(); i++) enabled.add(required.getStringUTF8(i));
            int flags = 0;
            if (available.contains(PORTABILITY_INSTANCE_EXT) && !enabled.contains(PORTABILITY_INSTANCE_EXT)) {
                enabled.add(PORTABILITY_INSTANCE_EXT);
                flags |= VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR;
            }
            PointerBuffer enabledBuf = stack.mallocPointer(enabled.size());
            for (String e : enabled) enabledBuf.put(stack.UTF8(e));
            enabledBuf.flip();

            VkApplicationInfo appInfo = VkApplicationInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_APPLICATION_INFO)
                    .pApplicationName(stack.UTF8("FarmvilleClone"))
                    .applicationVersion(VK_MAKE_VERSION(0, 1, 0))
                    .pEngineName(stack.UTF8("FarmEngine"))
                    .engineVersion(VK_MAKE_VERSION(0, 1, 0))
                    .apiVersion(VK_API_VERSION_1_3);
            VkInstanceCreateInfo createInfo = VkInstanceCreateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO)
                    .pApplicationInfo(appInfo)
                    .ppEnabledExtensionNames(enabledBuf)
                    .flags(flags);
            if (System.getenv("FARM_VALIDATE") != null) {
                enableValidationLayer(createInfo, stack);
            }
            PointerBuffer pInstance = stack.mallocPointer(1);
            check(vkCreateInstance(createInfo, null, pInstance), "vkCreateInstance");
            instance = new VkInstance(pInstance.get(0), createInfo);
        }
    }

    /** Enables VK_LAYER_KHRONOS_validation when present. Layer messages go to stdout by default. */
    private void enableValidationLayer(VkInstanceCreateInfo createInfo, MemoryStack stack) {
        IntBuffer pCount = stack.mallocInt(1);
        if (vkEnumerateInstanceLayerProperties(pCount, null) != VK_SUCCESS) {
            log.warn("FARM_VALIDATE set but cannot enumerate layers");
            return;
        }
        org.lwjgl.vulkan.VkLayerProperties.Buffer layers =
                org.lwjgl.vulkan.VkLayerProperties.malloc(pCount.get(0), stack);
        if (vkEnumerateInstanceLayerProperties(pCount, layers) != VK_SUCCESS) {
            log.warn("FARM_VALIDATE set but layer enumeration failed");
            return;
        }
        for (int i = 0; i < layers.capacity(); i++) {
            if (layers.get(i).layerNameString().equals("VK_LAYER_KHRONOS_validation")) {
                PointerBuffer names = stack.mallocPointer(1);
                names.put(0, stack.UTF8("VK_LAYER_KHRONOS_validation"));
                createInfo.ppEnabledLayerNames(names);
                log.info("validation layer enabled");
                return;
            }
        }
        log.warn("FARM_VALIDATE set but VK_LAYER_KHRONOS_validation not found (check VK_ADD_LAYER_PATH)");
    }

    private void createSurface() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer pSurface = stack.mallocLong(1);
            check(glfwCreateWindowSurface(instance, window, null, pSurface), "glfwCreateWindowSurface");
            surface = pSurface.get(0);
        }
    }

    private void pickPhysicalDevice() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer pCount = stack.mallocInt(1);
            check(vkEnumeratePhysicalDevices(instance, pCount, null), "enumerate GPUs count");
            int count = pCount.get(0);
            if (count == 0) throw new IllegalStateException("no Vulkan physical devices");
            PointerBuffer handles = stack.mallocPointer(count);
            check(vkEnumeratePhysicalDevices(instance, pCount, handles), "enumerate GPUs");
            VkPhysicalDevice best = null;
            int bestScore = -1;
            for (int i = 0; i < count; i++) {
                VkPhysicalDevice pd = new VkPhysicalDevice(handles.get(i), instance);
                int score = rateDevice(pd);
                VkPhysicalDeviceProperties props = VkPhysicalDeviceProperties.calloc(stack);
                vkGetPhysicalDeviceProperties(pd, props);
                log.info("GPU {}: {} (score {})", i, props.deviceNameString(), score);
                if (score > bestScore) {
                    bestScore = score;
                    best = pd;
                }
            }
            if (best == null || bestScore < 0) throw new IllegalStateException("no suitable Vulkan GPU");
            physicalDevice = best;
            int[] families = findQueueFamilies(physicalDevice);
            graphicsFamily = families[0];
            presentFamily = families[1];
        }
    }

    /** -1 = unusable; higher = better. Heap-allocates: GPUs expose 100+ extensions (RADV). */
    private int rateDevice(VkPhysicalDevice pd) {
        int[] families;
        try {
            families = findQueueFamilies(pd);
        } catch (IllegalStateException e) {
            return -1;
        }
        if (families[0] < 0 || families[1] < 0) return -1;
        if (!hasExtension(pd, SWAPCHAIN_EXT)) return -1;
        if (!hasAdequateSwapchain(pd)) return -1;
        int score = 100;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkPhysicalDeviceProperties props = VkPhysicalDeviceProperties.calloc(stack);
            vkGetPhysicalDeviceProperties(pd, props);
            if (props.deviceType() == VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU) score += 1000;
        }
        return score;
    }

    /**
     * Heap-allocated on purpose: must NOT use the thread MemoryStack — a RADV-style
     * driver exposes 100+ extensions (~264 B each) and blows the 64 KiB stack frame.
     */
    private boolean hasExtension(VkPhysicalDevice pd, String name) {
        IntBuffer pCount = MemoryUtil.memAllocInt(1);
        VkExtensionProperties.Buffer props = null;
        try {
            if (vkEnumerateDeviceExtensionProperties(pd, (String) null, pCount, null) != VK_SUCCESS) {
                return false;
            }
            props = VkExtensionProperties.malloc(pCount.get(0));
            if (vkEnumerateDeviceExtensionProperties(pd, (String) null, pCount, props) != VK_SUCCESS) {
                return false;
            }
            for (int i = 0; i < props.capacity(); i++) {
                if (props.get(i).extensionNameString().equals(name)) return true;
            }
            return false;
        } finally {
            if (props != null) props.free();
            MemoryUtil.memFree(pCount);
        }
    }

    private boolean hasAdequateSwapchain(VkPhysicalDevice pd) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer pCount = stack.mallocInt(1);
            if (vkGetPhysicalDeviceSurfaceFormatsKHR(pd, surface, pCount, null) != VK_SUCCESS || pCount.get(0) == 0) {
                return false;
            }
            if (vkGetPhysicalDeviceSurfacePresentModesKHR(pd, surface, pCount, null) != VK_SUCCESS || pCount.get(0) == 0) {
                return false;
            }
            return true;
        }
    }

    /** Returns {graphicsFamily, presentFamily}, -1 if missing. */
    private int[] findQueueFamilies(VkPhysicalDevice pd) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer pCount = stack.mallocInt(1);
            vkGetPhysicalDeviceQueueFamilyProperties(pd, pCount, null);
            VkQueueFamilyProperties.Buffer families =
                    VkQueueFamilyProperties.malloc(pCount.get(0), stack);
            vkGetPhysicalDeviceQueueFamilyProperties(pd, pCount, families);
            int graphics = -1;
            int present = -1;
            IntBuffer supported = stack.mallocInt(1);
            for (int i = 0; i < families.capacity(); i++) {
                if ((families.get(i).queueFlags() & VK_QUEUE_GRAPHICS_BIT) != 0) graphics = i;
                vkGetPhysicalDeviceSurfaceSupportKHR(pd, i, surface, supported);
                if (supported.get(0) != 0) present = i;
                if (graphics >= 0 && present >= 0) break;
            }
            if (graphics < 0 || present < 0) throw new IllegalStateException("missing queue families");
            return new int[]{graphics, present};
        }
    }

    private void createLogicalDevice() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            int[] unique = graphicsFamily == presentFamily
                    ? new int[]{graphicsFamily}
                    : new int[]{graphicsFamily, presentFamily};
            VkDeviceQueueCreateInfo.Buffer queueInfos = VkDeviceQueueCreateInfo.calloc(unique.length, stack);
            for (int i = 0; i < unique.length; i++) {
                queueInfos.get(i)
                        .sType(org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO)
                        .queueFamilyIndex(unique[i])
                        .pQueuePriorities(stack.floats(1.0f));
            }
            List<String> exts = new ArrayList<>();
            exts.add(SWAPCHAIN_EXT);
            if (hasExtension(physicalDevice, PORTABILITY_SUBSET_EXT)) exts.add(PORTABILITY_SUBSET_EXT);
            PointerBuffer extBuf = stack.mallocPointer(exts.size());
            for (String e : exts) extBuf.put(stack.UTF8(e));
            extBuf.flip();
            VkDeviceCreateInfo createInfo = VkDeviceCreateInfo.calloc(stack)
                    .sType(org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO)
                    .pQueueCreateInfos(queueInfos)
                    .ppEnabledExtensionNames(extBuf)
                    .pEnabledFeatures(VkPhysicalDeviceFeatures.calloc(stack));
            PointerBuffer pDevice = stack.mallocPointer(1);
            check(vkCreateDevice(physicalDevice, createInfo, null, pDevice), "vkCreateDevice");
            device = new VkDevice(pDevice.get(0), physicalDevice, createInfo);
            PointerBuffer pQueue = stack.mallocPointer(1);
            vkGetDeviceQueue(device, graphicsFamily, 0, pQueue);
            graphicsQueue = new VkQueue(pQueue.get(0), device);
            vkGetDeviceQueue(device, presentFamily, 0, pQueue);
            presentQueue = new VkQueue(pQueue.get(0), device);
        }
    }

    private void createSwapchainObjects() {
        createSwapchain();
        createImageViews();
        createRenderPass();
        createDepthResources();
        createFramebuffers();
    }

    private void createSwapchain() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkSurfaceCapabilitiesKHR caps = VkSurfaceCapabilitiesKHR.calloc(stack);
            check(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(physicalDevice, surface, caps), "surface caps");

            IntBuffer pCount = stack.mallocInt(1);
            check(vkGetPhysicalDeviceSurfaceFormatsKHR(physicalDevice, surface, pCount, null), "surface formats count");
            VkSurfaceFormatKHR.Buffer formats = VkSurfaceFormatKHR.malloc(pCount.get(0), stack);
            check(vkGetPhysicalDeviceSurfaceFormatsKHR(physicalDevice, surface, pCount, formats), "surface formats");

            check(vkGetPhysicalDeviceSurfacePresentModesKHR(physicalDevice, surface, pCount, null), "present modes count");
            IntBuffer modes = stack.mallocInt(pCount.get(0));
            check(vkGetPhysicalDeviceSurfacePresentModesKHR(physicalDevice, surface, pCount, modes), "present modes");

            VkSurfaceFormatKHR fmt = chooseFormat(formats);
            int presentMode = choosePresentMode(modes);
            swapchainFormat = fmt.format();
            VkExtent2D extent = chooseExtent(caps, stack);
            swapchainW = extent.width();
            swapchainH = extent.height();

            int imageCount = caps.minImageCount() + 1;
            if (caps.maxImageCount() > 0 && imageCount > caps.maxImageCount()) imageCount = caps.maxImageCount();

            // TRANSFER_SRC enables the --screenshot readback path; refused by (rare)
            // drivers that don't advertise it, in which case screenshots are skipped.
            int usage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
            screenshotSupported =
                    (caps.supportedUsageFlags() & VK_IMAGE_USAGE_TRANSFER_SRC_BIT) != 0;
            if (screenshotSupported) {
                usage |= VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
            }
            VkSwapchainCreateInfoKHR createInfo = VkSwapchainCreateInfoKHR.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR)
                    .surface(surface)
                    .minImageCount(imageCount)
                    .imageFormat(swapchainFormat)
                    .imageColorSpace(fmt.colorSpace())
                    .imageExtent(extent)
                    .imageArrayLayers(1)
                    .imageUsage(usage);
            if (graphicsFamily != presentFamily) {
                createInfo.imageSharingMode(VK_SHARING_MODE_CONCURRENT)
                        .pQueueFamilyIndices(stack.ints(graphicsFamily, presentFamily));
            } else {
                createInfo.imageSharingMode(VK_SHARING_MODE_EXCLUSIVE);
            }
            createInfo.preTransform(caps.currentTransform())
                    .compositeAlpha(VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR)
                    .presentMode(presentMode)
                    .clipped(true)
                    .oldSwapchain(NULL);
            LongBuffer pSwapchain = stack.mallocLong(1);
            check(vkCreateSwapchainKHR(device, createInfo, null, pSwapchain), "vkCreateSwapchainKHR");
            swapchain = pSwapchain.get(0);

            check(vkGetSwapchainImagesKHR(device, swapchain, pCount, null), "swapchain images count");
            LongBuffer images = stack.mallocLong(pCount.get(0));
            check(vkGetSwapchainImagesKHR(device, swapchain, pCount, images), "swapchain images");
            swapchainImages = new long[images.capacity()];
            for (int i = 0; i < images.capacity(); i++) swapchainImages[i] = images.get(i);
        }
    }

    private static VkSurfaceFormatKHR chooseFormat(VkSurfaceFormatKHR.Buffer formats) {
        for (int i = 0; i < formats.capacity(); i++) {
            VkSurfaceFormatKHR f = formats.get(i);
            if (f.format() == VK_FORMAT_B8G8R8A8_SRGB && f.colorSpace() == VK_COLOR_SPACE_SRGB_NONLINEAR_KHR) {
                return f;
            }
        }
        return formats.get(0);
    }

    private static int choosePresentMode(IntBuffer modes) {
        for (int i = 0; i < modes.capacity(); i++) {
            if (modes.get(i) == VK_PRESENT_MODE_MAILBOX_KHR) return VK_PRESENT_MODE_MAILBOX_KHR;
        }
        return VK_PRESENT_MODE_FIFO_KHR;
    }

    private static VkExtent2D chooseExtent(VkSurfaceCapabilitiesKHR caps, MemoryStack stack) {
        VkExtent2D current = caps.currentExtent();
        if (current.width() != 0xFFFFFFFF) return current;
        IntBuffer w = stack.mallocInt(1);
        IntBuffer h = stack.mallocInt(1);
        glfwGetFramebufferSize(getWindowFromCaps(), w, h);
        int width = Math.max(caps.minImageExtent().width(),
                Math.min(caps.maxImageExtent().width(), w.get(0)));
        int height = Math.max(caps.minImageExtent().height(),
                Math.min(caps.maxImageExtent().height(), h.get(0)));
        VkExtent2D extent = VkExtent2D.calloc(stack);
        extent.width(width).height(height);
        return extent;
    }

    // Window handle for extent fallback; set before createSwapchain runs.
    private static long windowForExtent;
    private static long getWindowFromCaps() {
        return windowForExtent;
    }

    private void createImageViews() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            imageViews = new long[swapchainImages.length];
            for (int i = 0; i < swapchainImages.length; i++) {
                VkImageViewCreateInfo createInfo = VkImageViewCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO)
                        .image(swapchainImages[i])
                        .viewType(VK_IMAGE_VIEW_TYPE_2D)
                        .format(swapchainFormat)
                        .subresourceRange(s -> s
                                .aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                                .baseMipLevel(0)
                                .levelCount(1)
                                .baseArrayLayer(0)
                                .layerCount(1));
                LongBuffer pView = stack.mallocLong(1);
                check(vkCreateImageView(device, createInfo, null, pView), "vkCreateImageView");
                imageViews[i] = pView.get(0);
            }
        }
    }

    private void createRenderPass() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            depthFormat = findDepthFormat();
            VkAttachmentDescription.Buffer attachments = VkAttachmentDescription.calloc(2, stack);
            attachments.get(0)
                    .format(swapchainFormat)
                    .samples(VK_SAMPLE_COUNT_1_BIT)
                    .loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR)
                    .storeOp(VK_ATTACHMENT_STORE_OP_STORE)
                    .stencilLoadOp(VK_ATTACHMENT_LOAD_OP_DONT_CARE)
                    .stencilStoreOp(VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .initialLayout(VK_IMAGE_LAYOUT_UNDEFINED)
                    .finalLayout(VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
            attachments.get(1)
                    .format(depthFormat)
                    .samples(VK_SAMPLE_COUNT_1_BIT)
                    .loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR)
                    .storeOp(VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .stencilLoadOp(VK_ATTACHMENT_LOAD_OP_DONT_CARE)
                    .stencilStoreOp(VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .initialLayout(VK_IMAGE_LAYOUT_UNDEFINED)
                    .finalLayout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL);

            VkAttachmentReference.Buffer colorRef = VkAttachmentReference.calloc(1, stack)
                    .attachment(0)
                    .layout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
            VkAttachmentReference depthRef = VkAttachmentReference.calloc(stack)
                    .attachment(1)
                    .layout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL);
            VkSubpassDescription.Buffer subpass = VkSubpassDescription.calloc(1, stack)
                    .pipelineBindPoint(VK_PIPELINE_BIND_POINT_GRAPHICS)
                    .colorAttachmentCount(1)
                    .pColorAttachments(colorRef)
                    .pDepthStencilAttachment(depthRef);
            VkSubpassDependency.Buffer dependency = VkSubpassDependency.calloc(1, stack)
                    .srcSubpass(VK_SUBPASS_EXTERNAL)
                    .dstSubpass(0)
                    .srcStageMask(VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT
                            | VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT)
                    .dstStageMask(VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT
                            | VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT)
                    .srcAccessMask(0)
                    .dstAccessMask(VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT
                            | org.lwjgl.vulkan.VK10.VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT)
                    .dependencyFlags(VK_DEPENDENCY_BY_REGION_BIT);
            VkRenderPassCreateInfo createInfo = VkRenderPassCreateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO)
                    .pAttachments(attachments)
                    .pSubpasses(subpass)
                    .pDependencies(dependency);
            LongBuffer pPass = stack.mallocLong(1);
            check(vkCreateRenderPass(device, createInfo, null, pPass), "vkCreateRenderPass");
            renderPass = pPass.get(0);
        }
    }

    private int findDepthFormat() {
        int[] candidates = {VK_FORMAT_D32_SFLOAT, VK_FORMAT_D24_UNORM_S8_UINT, VK_FORMAT_D16_UNORM};
        try (MemoryStack stack = MemoryStack.stackPush()) {
            for (int fmt : candidates) {
                VkFormatProperties props = VkFormatProperties.calloc(stack);
                vkGetPhysicalDeviceFormatProperties(physicalDevice, fmt, props);
                if ((props.optimalTilingFeatures() & VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT) != 0) {
                    return fmt;
                }
            }
        }
        throw new IllegalStateException("no suitable depth format");
    }

    private void createDepthResources() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkImageCreateInfo imageInfo = VkImageCreateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO)
                    .imageType(VK_IMAGE_TYPE_2D)
                    .format(depthFormat)
                    .extent(e -> e.width(swapchainW).height(swapchainH).depth(1))
                    .mipLevels(1)
                    .arrayLayers(1)
                    .samples(VK_SAMPLE_COUNT_1_BIT)
                    .tiling(VK_IMAGE_TILING_OPTIMAL)
                    .usage(VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT)
                    .sharingMode(VK_SHARING_MODE_EXCLUSIVE)
                    .initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
            LongBuffer pImage = stack.mallocLong(1);
            check(vkCreateImage(device, imageInfo, null, pImage), "vkCreate depth image");
            depthImage = pImage.get(0);
            VkMemoryRequirements memReq = VkMemoryRequirements.calloc(stack);
            vkGetImageMemoryRequirements(device, depthImage, memReq);
            VkMemoryAllocateInfo allocInfo = VkMemoryAllocateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
                    .allocationSize(memReq.size())
                    .memoryTypeIndex(findMemoryType(memReq.memoryTypeBits(), VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT));
            LongBuffer pMem = stack.mallocLong(1);
            check(vkAllocateMemory(device, allocInfo, null, pMem), "vkAllocate depth memory");
            depthMemory = pMem.get(0);
            check(vkBindImageMemory(device, depthImage, depthMemory, 0), "vkBind depth memory");
            VkImageViewCreateInfo viewInfo = VkImageViewCreateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO)
                    .image(depthImage)
                    .viewType(VK_IMAGE_VIEW_TYPE_2D)
                    .format(depthFormat)
                    .subresourceRange(s -> s
                            .aspectMask(VK_IMAGE_ASPECT_DEPTH_BIT)
                            .baseMipLevel(0)
                            .levelCount(1)
                            .baseArrayLayer(0)
                            .layerCount(1));
            LongBuffer pView = stack.mallocLong(1);
            check(vkCreateImageView(device, viewInfo, null, pView), "vkCreate depth view");
            depthView = pView.get(0);
        }
    }

    private void createFramebuffers() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            framebuffers = new long[imageViews.length];
            for (int i = 0; i < imageViews.length; i++) {
                LongBuffer attachments = stack.mallocLong(2);
                attachments.put(0, imageViews[i]);
                attachments.put(1, depthView);
                VkFramebufferCreateInfo createInfo = VkFramebufferCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO)
                        .renderPass(renderPass)
                        .pAttachments(attachments)
                        .width(swapchainW)
                        .height(swapchainH)
                        .layers(1);
                LongBuffer pFb = stack.mallocLong(1);
                check(vkCreateFramebuffer(device, createInfo, null, pFb), "vkCreateFramebuffer");
                framebuffers[i] = pFb.get(0);
            }
        }
    }

    private void createPipeline() {
        // Push-constant overflow guard: our scene block is exactly 128 B (Vulkan's guaranteed
        // minimum), but verify against the actual device limit before building pipelines.
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkPhysicalDeviceProperties props = VkPhysicalDeviceProperties.calloc(stack);
            vkGetPhysicalDeviceProperties(physicalDevice, props);
            int maxPush = props.limits().maxPushConstantsSize();
            if (maxPush < SCENE_PUSH_BYTES) {
                throw new IllegalStateException("device maxPushConstantSize=" + maxPush
                        + " < required " + SCENE_PUSH_BYTES);
            }
        }
        ByteBuffer vertSpv = null;
        ByteBuffer fragSpv = null;
        try {
            vertSpv = ShaderLoader.compileVertex();
            fragSpv = ShaderLoader.compileFragment();
            try (MemoryStack stack = MemoryStack.stackPush()) {
                long vertModule = createShaderModule(vertSpv, stack);
                long fragModule = createShaderModule(fragSpv, stack);
                VkPipelineShaderStageCreateInfo.Buffer stages = VkPipelineShaderStageCreateInfo.calloc(2, stack);
                stages.get(0)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO)
                        .stage(org.lwjgl.vulkan.VK10.VK_SHADER_STAGE_VERTEX_BIT)
                        .module(vertModule)
                        .pName(stack.UTF8("main"));
                stages.get(1)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO)
                        .stage(org.lwjgl.vulkan.VK10.VK_SHADER_STAGE_FRAGMENT_BIT)
                        .module(fragModule)
                        .pName(stack.UTF8("main"));

                VkVertexInputBindingDescription.Buffer binding = VkVertexInputBindingDescription.calloc(1, stack)
                        .binding(0)
                        .stride(VERTEX_FLOATS * Float.BYTES)
                        .inputRate(org.lwjgl.vulkan.VK10.VK_VERTEX_INPUT_RATE_VERTEX);
                VkVertexInputAttributeDescription.Buffer attrs = VkVertexInputAttributeDescription.calloc(3, stack);
                attrs.get(0).binding(0).location(0).format(VK_FORMAT_R32G32B32_SFLOAT).offset(0);
                attrs.get(1).binding(0).location(1).format(VK_FORMAT_R32G32B32_SFLOAT).offset(3 * Float.BYTES);
                attrs.get(2).binding(0).location(2).format(VK_FORMAT_R32G32B32_SFLOAT).offset(6 * Float.BYTES);
                VkPipelineVertexInputStateCreateInfo vertexInput = VkPipelineVertexInputStateCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO)
                        .pVertexBindingDescriptions(binding)
                        .pVertexAttributeDescriptions(attrs);

                VkPipelineInputAssemblyStateCreateInfo inputAssembly = VkPipelineInputAssemblyStateCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO)
                        .topology(VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST)
                        .primitiveRestartEnable(false);
                VkPipelineViewportStateCreateInfo viewportState = VkPipelineViewportStateCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO)
                        .viewportCount(1)
                        .scissorCount(1);
                VkPipelineRasterizationStateCreateInfo rasterizer = VkPipelineRasterizationStateCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO)
                        .depthClampEnable(false)
                        .rasterizerDiscardEnable(false)
                        .polygonMode(VK_POLYGON_MODE_FILL)
                        .cullMode(VK_CULL_MODE_NONE)
                        .frontFace(VK_FRONT_FACE_COUNTER_CLOCKWISE)
                        .depthBiasEnable(false)
                        .lineWidth(1.0f);
                VkPipelineMultisampleStateCreateInfo multisample = VkPipelineMultisampleStateCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO)
                        .rasterizationSamples(VK_SAMPLE_COUNT_1_BIT);
                VkPipelineDepthStencilStateCreateInfo depthStencil = VkPipelineDepthStencilStateCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_DEPTH_STENCIL_STATE_CREATE_INFO)
                        .depthTestEnable(true)
                        .depthWriteEnable(true)
                        .depthCompareOp(VK_COMPARE_OP_LESS_OR_EQUAL)
                        .depthBoundsTestEnable(false)
                        .stencilTestEnable(false);
                VkPipelineColorBlendAttachmentState.Buffer blendAttachment =
                        VkPipelineColorBlendAttachmentState.calloc(1, stack)
                                .blendEnable(false)
                                .colorWriteMask(VK_COLOR_COMPONENT_R_BIT | VK_COLOR_COMPONENT_G_BIT
                                        | VK_COLOR_COMPONENT_B_BIT | VK_COLOR_COMPONENT_A_BIT);
                VkPipelineColorBlendStateCreateInfo colorBlend = VkPipelineColorBlendStateCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO)
                        .logicOpEnable(false)
                        .pAttachments(blendAttachment);
                VkPipelineDynamicStateCreateInfo dynamicState = VkPipelineDynamicStateCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO)
                        .pDynamicStates(stack.ints(VK_DYNAMIC_STATE_VIEWPORT, VK_DYNAMIC_STATE_SCISSOR));
                VkPushConstantRange.Buffer pushRange = VkPushConstantRange.calloc(1, stack)
                        .stageFlags(VK_SHADER_STAGE_VERTEX_BIT)
                        .offset(0)
                        .size(SCENE_PUSH_BYTES);
                VkPipelineLayoutCreateInfo layoutInfo = VkPipelineLayoutCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO)
                        .pPushConstantRanges(pushRange);
                LongBuffer pLayout = stack.mallocLong(1);
                check(vkCreatePipelineLayout(device, layoutInfo, null, pLayout), "vkCreatePipelineLayout");
                pipelineLayout = pLayout.get(0);

                VkGraphicsPipelineCreateInfo.Buffer pipelineInfo = VkGraphicsPipelineCreateInfo.calloc(1, stack)
                        .sType(VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO)
                        .pStages(stages)
                        .pVertexInputState(vertexInput)
                        .pInputAssemblyState(inputAssembly)
                        .pViewportState(viewportState)
                        .pRasterizationState(rasterizer)
                        .pMultisampleState(multisample)
                        .pDepthStencilState(depthStencil)
                        .pColorBlendState(colorBlend)
                        .pDynamicState(dynamicState)
                        .layout(pipelineLayout)
                        .renderPass(renderPass)
                        .subpass(0)
                        .basePipelineHandle(NULL)
                        .basePipelineIndex(-1);
                LongBuffer pPipeline = stack.mallocLong(1);
                check(vkCreateGraphicsPipelines(device, NULL, pipelineInfo, null, pPipeline),
                        "vkCreateGraphicsPipelines");
                graphicsPipeline = pPipeline.get(0);

                depthStencil.depthTestEnable(false).depthWriteEnable(false);
                check(vkCreateGraphicsPipelines(device, NULL, pipelineInfo, null, pPipeline),
                        "vkCreateGraphicsPipelines (hud)");
                hudPipeline = pPipeline.get(0);
                vkDestroyShaderModule(device, vertModule, null);
                vkDestroyShaderModule(device, fragModule, null);
            }
        } finally {
            if (vertSpv != null) MemoryUtil.memFree(vertSpv);
            if (fragSpv != null) MemoryUtil.memFree(fragSpv);
        }
        createSkyPipeline();
    }

    /**
     * Sky background pipeline: fullscreen triangle from gl_VertexIndex (no vertex input),
     * depth test/write off, own pipeline layout whose push range covers VERTEX|FRAGMENT so
     * both sky stages read the same 112-byte block. Drawn first each frame; the scene and
     * HUD overdraw it.
     */
    private void createSkyPipeline() {
        ByteBuffer vertSpv = null;
        ByteBuffer fragSpv = null;
        try {
            vertSpv = ShaderLoader.compileSkyVertex();
            fragSpv = ShaderLoader.compileSkyFragment();
            try (MemoryStack stack = MemoryStack.stackPush()) {
                long vertModule = createShaderModule(vertSpv, stack);
                long fragModule = createShaderModule(fragSpv, stack);
                VkPipelineShaderStageCreateInfo.Buffer stages = VkPipelineShaderStageCreateInfo.calloc(2, stack);
                stages.get(0)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO)
                        .stage(VK_SHADER_STAGE_VERTEX_BIT)
                        .module(vertModule)
                        .pName(stack.UTF8("main"));
                stages.get(1)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO)
                        .stage(VK_SHADER_STAGE_FRAGMENT_BIT)
                        .module(fragModule)
                        .pName(stack.UTF8("main"));

                // No vertex input: positions come from gl_VertexIndex in the shader.
                VkPipelineVertexInputStateCreateInfo vertexInput = VkPipelineVertexInputStateCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO);

                VkPipelineInputAssemblyStateCreateInfo inputAssembly = VkPipelineInputAssemblyStateCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO)
                        .topology(VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST)
                        .primitiveRestartEnable(false);
                VkPipelineViewportStateCreateInfo viewportState = VkPipelineViewportStateCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO)
                        .viewportCount(1)
                        .scissorCount(1);
                VkPipelineRasterizationStateCreateInfo rasterizer = VkPipelineRasterizationStateCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO)
                        .depthClampEnable(false)
                        .rasterizerDiscardEnable(false)
                        .polygonMode(VK_POLYGON_MODE_FILL)
                        .cullMode(VK_CULL_MODE_NONE)
                        .frontFace(VK_FRONT_FACE_COUNTER_CLOCKWISE)
                        .depthBiasEnable(false)
                        .lineWidth(1.0f);
                VkPipelineMultisampleStateCreateInfo multisample = VkPipelineMultisampleStateCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO)
                        .rasterizationSamples(VK_SAMPLE_COUNT_1_BIT);
                VkPipelineDepthStencilStateCreateInfo depthStencil = VkPipelineDepthStencilStateCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_DEPTH_STENCIL_STATE_CREATE_INFO)
                        .depthTestEnable(false)
                        .depthWriteEnable(false)
                        .depthCompareOp(VK_COMPARE_OP_LESS_OR_EQUAL)
                        .depthBoundsTestEnable(false)
                        .stencilTestEnable(false);
                VkPipelineColorBlendAttachmentState.Buffer blendAttachment =
                        VkPipelineColorBlendAttachmentState.calloc(1, stack)
                                .blendEnable(false)
                                .colorWriteMask(VK_COLOR_COMPONENT_R_BIT | VK_COLOR_COMPONENT_G_BIT
                                        | VK_COLOR_COMPONENT_B_BIT | VK_COLOR_COMPONENT_A_BIT);
                VkPipelineColorBlendStateCreateInfo colorBlend = VkPipelineColorBlendStateCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO)
                        .logicOpEnable(false)
                        .pAttachments(blendAttachment);
                VkPipelineDynamicStateCreateInfo dynamicState = VkPipelineDynamicStateCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO)
                        .pDynamicStates(stack.ints(VK_DYNAMIC_STATE_VIEWPORT, VK_DYNAMIC_STATE_SCISSOR));
                // Both sky stages declare the same push block; one range covers both.
                VkPushConstantRange.Buffer pushRange = VkPushConstantRange.calloc(1, stack)
                        .stageFlags(VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT)
                        .offset(0)
                        .size(SKY_PUSH_BYTES);
                VkPipelineLayoutCreateInfo layoutInfo = VkPipelineLayoutCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO)
                        .pPushConstantRanges(pushRange);
                LongBuffer pLayout = stack.mallocLong(1);
                check(vkCreatePipelineLayout(device, layoutInfo, null, pLayout), "vkCreatePipelineLayout (sky)");
                skyPipelineLayout = pLayout.get(0);

                VkGraphicsPipelineCreateInfo.Buffer pipelineInfo = VkGraphicsPipelineCreateInfo.calloc(1, stack)
                        .sType(VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO)
                        .pStages(stages)
                        .pVertexInputState(vertexInput)
                        .pInputAssemblyState(inputAssembly)
                        .pViewportState(viewportState)
                        .pRasterizationState(rasterizer)
                        .pMultisampleState(multisample)
                        .pDepthStencilState(depthStencil)
                        .pColorBlendState(colorBlend)
                        .pDynamicState(dynamicState)
                        .layout(skyPipelineLayout)
                        .renderPass(renderPass)
                        .subpass(0)
                        .basePipelineHandle(NULL)
                        .basePipelineIndex(-1);
                LongBuffer pPipeline = stack.mallocLong(1);
                check(vkCreateGraphicsPipelines(device, NULL, pipelineInfo, null, pPipeline),
                        "vkCreateGraphicsPipelines (sky)");
                skyPipeline = pPipeline.get(0);
                vkDestroyShaderModule(device, vertModule, null);
                vkDestroyShaderModule(device, fragModule, null);
            }
        } finally {
            if (vertSpv != null) MemoryUtil.memFree(vertSpv);
            if (fragSpv != null) MemoryUtil.memFree(fragSpv);
        }
    }

    private long createShaderModule(ByteBuffer spv, MemoryStack stack) {
        VkShaderModuleCreateInfo createInfo = VkShaderModuleCreateInfo.calloc(stack)
                .sType(VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO)
                .pCode(spv);
        LongBuffer pModule = stack.mallocLong(1);
        check(vkCreateShaderModule(device, createInfo, null, pModule), "vkCreateShaderModule");
        return pModule.get(0);
    }

    private void createMeshBuffers() {
        long[] vb = createBuffer(VERTEX_BUFFER_SIZE, VK_BUFFER_USAGE_VERTEX_BUFFER_BIT,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
        vertexBuffer = vb[0];
        vertexMemory = vb[1];
        long[] ib = createBuffer(INDEX_BUFFER_SIZE, VK_BUFFER_USAGE_INDEX_BUFFER_BIT,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
        indexBuffer = ib[0];
        indexMemory = ib[1];
    }

    private long[] createBuffer(long size, int usage, int properties) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkBufferCreateInfo bufferInfo = VkBufferCreateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO)
                    .size(size)
                    .usage(usage)
                    .sharingMode(VK_SHARING_MODE_EXCLUSIVE);
            LongBuffer pBuffer = stack.mallocLong(1);
            check(vkCreateBuffer(device, bufferInfo, null, pBuffer), "vkCreateBuffer");
            long buffer = pBuffer.get(0);
            VkMemoryRequirements memReq = VkMemoryRequirements.calloc(stack);
            vkGetBufferMemoryRequirements(device, buffer, memReq);
            VkMemoryAllocateInfo allocInfo = VkMemoryAllocateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
                    .allocationSize(memReq.size())
                    .memoryTypeIndex(findMemoryType(memReq.memoryTypeBits(), properties));
            LongBuffer pMem = stack.mallocLong(1);
            check(vkAllocateMemory(device, allocInfo, null, pMem), "vkAllocateMemory");
            long memory = pMem.get(0);
            check(vkBindBufferMemory(device, buffer, memory, 0), "vkBindBufferMemory");
            return new long[]{buffer, memory};
        }
    }

    private int findMemoryType(int typeFilter, int properties) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkPhysicalDeviceMemoryProperties memProps = VkPhysicalDeviceMemoryProperties.calloc(stack);
            vkGetPhysicalDeviceMemoryProperties(physicalDevice, memProps);
            for (int i = 0; i < memProps.memoryTypeCount(); i++) {
                if ((typeFilter & (1 << i)) != 0
                        && (memProps.memoryTypes(i).propertyFlags() & properties) == properties) {
                    return i;
                }
            }
        }
        throw new IllegalStateException("no suitable memory type");
    }

    private void createCommandPoolAndBuffers() {
        createCommandPool();
        allocateCommandBuffers();
    }

    private void createCommandPool() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkCommandPoolCreateInfo poolInfo = VkCommandPoolCreateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO)
                    .queueFamilyIndex(graphicsFamily)
                    .flags(org.lwjgl.vulkan.VK10.VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT);
            LongBuffer pPool = stack.mallocLong(1);
            check(vkCreateCommandPool(device, poolInfo, null, pPool), "vkCreateCommandPool");
            commandPool = pPool.get(0);
        }
    }

    private void allocateCommandBuffers() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkCommandBufferAllocateInfo allocInfo = VkCommandBufferAllocateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO)
                    .commandPool(commandPool)
                    .level(VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                    .commandBufferCount(framebuffers.length);
            PointerBuffer pBuffers = stack.mallocPointer(framebuffers.length);
            check(vkAllocateCommandBuffers(device, allocInfo, pBuffers), "vkAllocateCommandBuffers");
            commandBuffers = new VkCommandBuffer[framebuffers.length];
            for (int i = 0; i < framebuffers.length; i++) {
                commandBuffers[i] = new VkCommandBuffer(pBuffers.get(i), device);
            }
        }
    }

    private void createSyncObjects() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkSemaphoreCreateInfo semInfo = VkSemaphoreCreateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO);
            VkFenceCreateInfo fenceInfo = VkFenceCreateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_FENCE_CREATE_INFO)
                    .flags(org.lwjgl.vulkan.VK10.VK_FENCE_CREATE_SIGNALED_BIT);
            LongBuffer pHandle = stack.mallocLong(1);
            for (int i = 0; i < MAX_FRAMES_IN_FLIGHT; i++) {
                check(vkCreateSemaphore(device, semInfo, null, pHandle), "vkCreateSemaphore");
                imageAvailable[i] = pHandle.get(0);
                check(vkCreateSemaphore(device, semInfo, null, pHandle), "vkCreateSemaphore");
                renderFinished[i] = pHandle.get(0);
                check(vkCreateFence(device, fenceInfo, null, pHandle), "vkCreateFence");
                inFlight[i] = pHandle.get(0);
            }
        }
    }

    // ---- per-frame ----

    @Override
    public void render(FarmState farm, Camera camera, InputState input, EffectManager effects,
                       int fbW, int fbH, int selX, int selZ, long nowMillis) {
        if (framebufferResized || fbW != swapchainW || fbH != swapchainH) {
            framebufferResized = false;
            recreateSwapchain();
            return;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer fenceBuf = stack.mallocLong(1);
            fenceBuf.put(0, inFlight[currentFrame]);
            check(vkWaitForFences(device, fenceBuf, true, UINT64_MAX), "vkWaitForFences");

            IntBuffer pImageIndex = stack.mallocInt(1);
            int acquire = vkAcquireNextImageKHR(device, swapchain, UINT64_MAX,
                    imageAvailable[currentFrame], NULL, pImageIndex);
            if (acquire == VK_ERROR_OUT_OF_DATE_KHR) {
                recreateSwapchain();
                return;
            }
            check(acquire, "vkAcquireNextImageKHR");
            int imageIndex = pImageIndex.get(0);

            check(vkResetFences(device, fenceBuf), "vkResetFences");

            var mesh3D = FarmMeshBuilder.build(farm, selX, selZ, effects, nowMillis);
            var meshHud = (input != null)
                    ? HudBuilder.build(swapchainW, swapchainH, farm, input, nowMillis)
                    : null;
            uploadCombinedMesh(mesh3D, meshHud);

            float aspect = (float) swapchainW / Math.max(1, swapchainH);
            Matrix4f mvp = camera.viewProjection(aspect);
            float[] m = new float[16];
            mvp.get(m);
            DayLighting lighting = calculateDayLighting(nowMillis);

            // Wind-sway clock: monotonic seconds since renderer init (nowMillis is wall-clock
            // and can jump; sway must never pop backwards).
            float windSeconds = (float) ((System.nanoTime() - renderStartNanos) * 1e-9);
            ByteBuffer pushBytes = stack.malloc(SCENE_PUSH_BYTES);
            var fb = pushBytes.asFloatBuffer();
            fb.put(m);
            fb.put(lighting.sunX).put(lighting.sunY).put(lighting.sunZ).put(lighting.timeOfDay);
            fb.put(lighting.sunR).put(lighting.sunG).put(lighting.sunB).put(lighting.sunIntensity);
            fb.put(lighting.ambR).put(lighting.ambG).put(lighting.ambB).put(1.0f);
            fb.put(windSeconds).put(1.0f).put(0.0f).put(0.0f); // .x time, .y sway scale (scene)

            // Sky pass uniforms. The raw sun direction is recomputed from the SAME timeOfDay
            // that drives calculateDayLighting (lighting math untouched), and horizon/zenith
            // colors are derived from its sky values so lighting and sky always agree.
            float t = lighting.timeOfDay();
            double ang = 2.0 * Math.PI * (t - 0.25);
            float rx = (float) Math.cos(ang) * 0.75f;
            float ry = (float) Math.sin(ang);
            float rz = 0.45f;
            float rl = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
            rx /= rl; ry /= rl; rz /= rl;
            float sunVis = clamp01((ry + 0.12f) / 0.14f); // sun disc/glow fade around horizon
            float night = clamp01((0.06f - ry) / 0.22f);  // stars/moon fade in after sunset
            // Rays are reconstructed from a horizon-locked virtual camera: the orbit camera
            // always looks down (pitch 15..85 deg) and can never look up, so a dome aligned
            // with it would never show the horizon, sun disc, moon or stars. Pitch is locked
            // horizontal; yaw tracks the active celestial body (sun by day, moon by night)
            // with exponential smoothing, because the sun's azimuth only ever sweeps +/-59 deg
            // around +Z while the default orbit view looks ~215 deg — a purely world-locked
            // dome would keep both discs off-screen for the whole session. Eye position still
            // tracks the real camera. NOTE: JOML names elements m{col}{row}, so view row 2
            // (the back vector) is (m02, m12, m22), not (m20, m21, m22).
            Vector3f eye = camera.eye();
            Matrix4f sceneView = camera.view();
            float hx = -sceneView.m02(); // forward = -(view row 2); drop y for horizon lock
            float hz = -sceneView.m22();
            float hl = (float) Math.sqrt(hx * hx + hz * hz);
            if (hl < 1e-4f) {
                hx = 0.0f; hz = -1.0f; hl = 1.0f;
            }
            boolean useMoon = night > sunVis; // moon owns the sky once night takes over
            float targetYaw = (float) Math.atan2(useMoon ? -rx : rx, useMoon ? -rz : rz);
            long yawNanos = System.nanoTime();
            if (Float.isNaN(skyDomeYaw)) {
                skyDomeYaw = targetYaw; // first frame: snap so the disc is framed immediately
            } else {
                double dt = Math.max(0.0, (yawNanos - skyDomeYawNanos) * 1e-9);
                double diff = ((targetYaw - skyDomeYaw + Math.PI * 3) % (Math.PI * 2)) - Math.PI;
                skyDomeYaw += (float) (diff * (1.0 - Math.exp(-dt * 2.5))); // ~0.4 s settle
            }
            skyDomeYawNanos = yawNanos;
            float dx = (float) Math.sin(skyDomeYaw);
            float dz = (float) Math.cos(skyDomeYaw);
            Matrix4f skyView = new Matrix4f().lookAt(eye,
                    new Vector3f(eye.x + dx, eye.y, eye.z + dz),
                    new Vector3f(0, 1, 0));
            Matrix4f invVP = new Matrix4f(camera.projection(aspect).mul(skyView)).invert();
            float[] iv = new float[16];
            invVP.get(iv);
            ByteBuffer skyPush = stack.malloc(SKY_PUSH_BYTES);
            var sb = skyPush.asFloatBuffer();
            sb.put(iv);
            sb.put(rx).put(ry).put(rz).put(sunVis);
            sb.put(Math.min(1.0f, lighting.skyR() * 1.35f + 0.04f))
                    .put(Math.min(1.0f, lighting.skyG() * 1.28f + 0.04f))
                    .put(Math.min(1.0f, lighting.skyB() * 1.18f + 0.05f))
                    .put(night);
            sb.put(lighting.skyR() * 0.62f)
                    .put(lighting.skyG() * 0.72f)
                    .put(Math.min(1.0f, lighting.skyB() * 1.08f))
                    .put(0.0f);

            renderCalls++;
            boolean doShot = screenshotPath != null && !screenshotDone && renderCalls >= 20;
            if (doShot) {
                log.info("SHOT frame: imageIndex={} renderPass=0x{} fb=0x{} img=0x{} pipe=0x{} idxCount={} extent={}x{}",
                        imageIndex, Long.toHexString(renderPass),
                        Long.toHexString(framebuffers[imageIndex]),
                        Long.toHexString(swapchainImages[imageIndex]),
                        Long.toHexString(graphicsPipeline), indexCount, swapchainW, swapchainH);
                log.info("SHOT mem: vbuf=0x{} vmem=0x{} ibuf=0x{} imem=0x{} sbuf=0x{} smem=0x{}",
                        Long.toHexString(vertexBuffer), Long.toHexString(vertexMemory),
                        Long.toHexString(indexBuffer), Long.toHexString(indexMemory),
                        Long.toHexString(screenshotBuffer), Long.toHexString(screenshotMemory));
            }
            if (doShot && !screenshotSupported) {
                log.warn("--screenshot not supported by this swapchain (no TRANSFER_SRC usage)");
                screenshotDone = true;
                doShot = false;
            }

            VkCommandBuffer cmd = commandBuffers[imageIndex];
            check(vkResetCommandBuffer(cmd, 0), "vkResetCommandBuffer");
            recordCommandBuffer(cmd, imageIndex, pushBytes, skyPush, windSeconds, lighting, doShot, stack);

            // NOTE: LWJGL 3.4.3 does NOT auto-set waitSemaphoreCount from pWaitSemaphores
            // (verified by StructAutoCountTest) — set it explicitly AFTER the pointer setter.
            // (commandBufferCount/signalSemaphoreCount auto-count correctly; those setters
            // don't even exist, so explicit is not an option there.)
            VkSubmitInfo submitInfo = VkSubmitInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_SUBMIT_INFO)
                    .pWaitSemaphores(stack.longs(imageAvailable[currentFrame]))
                    .pWaitDstStageMask(stack.ints(VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT))
                    .pCommandBuffers(stack.pointers(cmd))
                    .pSignalSemaphores(stack.longs(renderFinished[currentFrame]))
                    .waitSemaphoreCount(1);
            int submittedSlot = currentFrame;
            check(vkQueueSubmit(graphicsQueue, submitInfo, inFlight[currentFrame]), "vkQueueSubmit");

            // Present auto-counts verified working (StructAutoCountTest); swapchainCount
            // set explicitly (its auto-count is broken, same codegen quirk).
            VkPresentInfoKHR presentInfo = VkPresentInfoKHR.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_PRESENT_INFO_KHR)
                    .pWaitSemaphores(stack.longs(renderFinished[currentFrame]))
                    .pSwapchains(stack.longs(swapchain))
                    .pImageIndices(pImageIndex)
                    .swapchainCount(1);
            int present = vkQueuePresentKHR(presentQueue, presentInfo);
            if (doShot) {
                // Fence covers the copy (same submit): wait, then read back + write PNG.
                LongBuffer shotFence = stack.mallocLong(1);
                shotFence.put(0, inFlight[submittedSlot]);
                check(vkWaitForFences(device, shotFence, true, UINT64_MAX), "vkWaitForFences(shot)");
                saveScreenshot();
                screenshotDone = true;
            }
            if (present == VK_ERROR_OUT_OF_DATE_KHR || present == VK_SUBOPTIMAL_KHR || framebufferResized) {
                framebufferResized = false;
                recreateSwapchain();
            } else {
                check(present, "vkQueuePresentKHR");
            }
            currentFrame = (currentFrame + 1) % MAX_FRAMES_IN_FLIGHT;
        }
    }

    private void uploadMesh(FarmMeshBuilder.MeshData mesh) {
        uploadCombinedMesh(mesh, null);
    }

    private void uploadCombinedMesh(FarmMeshBuilder.MeshData mesh3D, FarmMeshBuilder.MeshData meshHud) {
        float[] v3D = mesh3D.vertices();
        int[] i3D = mesh3D.indices();
        float[] vHud = (meshHud != null) ? meshHud.vertices() : new float[0];
        int[] iHud = (meshHud != null) ? meshHud.indices() : new int[0];

        int totalVertFloats = v3D.length + vHud.length;
        int totalIndices = i3D.length + iHud.length;

        // Tripwire: the fixed buffers are sized from FarmMeshBuilder.MAX_SCENE_QUADS +
        // HudBuilder.MAX_HUD_QUADS, and neither builder's emitters bounds-check. A breach means a
        // budget constant drifted from what the emitters actually write — fail loudly with exact
        // numbers instead of mapping memory past the allocation (UB) or crashing mid-frame.
        long vBytes = (long) totalVertFloats * Float.BYTES;
        long iBytes = (long) totalIndices * Integer.BYTES;
        if (vBytes > VERTEX_BUFFER_SIZE || iBytes > INDEX_BUFFER_SIZE) {
            throw new IllegalStateException("mesh exceeds fixed buffer capacity: verts=" + vBytes
                    + "/" + VERTEX_BUFFER_SIZE + " bytes, indices=" + iBytes + "/" + INDEX_BUFFER_SIZE
                    + " (budget quads=" + MAX_MESH_QUADS + ")");
        }

        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer pData = stack.mallocPointer(1);
            check(vkMapMemory(device, vertexMemory, 0, vBytes, 0, pData), "vkMap vertex");
            var fb = pData.getByteBuffer(0, (int) vBytes).asFloatBuffer();
            fb.put(v3D);
            if (vHud.length > 0) fb.put(vHud);
            vkUnmapMemory(device, vertexMemory);

            check(vkMapMemory(device, indexMemory, 0, iBytes, 0, pData), "vkMap index");
            var ib = pData.getByteBuffer(0, (int) iBytes).asIntBuffer();
            ib.put(i3D);
            if (iHud.length > 0) {
                int baseVert = v3D.length / VERTEX_FLOATS;
                for (int idx : iHud) {
                    ib.put(idx + baseVert);
                }
            }
            vkUnmapMemory(device, indexMemory);
        }
        indexCount3D = i3D.length;
        indexCountHud = iHud.length;
        indexCount = totalIndices;
    }

    public record DayLighting(
            float sunX, float sunY, float sunZ, float timeOfDay,
            float sunR, float sunG, float sunB, float sunIntensity,
            float ambR, float ambG, float ambB,
            float skyR, float skyG, float skyB
    ) {}

    public static DayLighting calculateDayLighting(long nowMillis) {
        float t = (nowMillis % 120_000L) / 120_000.0f; // 120s day/night cycle
        double angle = 2.0 * Math.PI * (t - 0.25);
        float sunX = (float) Math.cos(angle) * 0.75f;
        float sunY = (float) Math.sin(angle);
        float sunZ = 0.45f;
        float len = (float) Math.sqrt(sunX * sunX + sunY * sunY + sunZ * sunZ);
        sunX /= len; sunY /= len; sunZ /= len;

        float sunR, sunG, sunB, sunInt;
        float ambR, ambG, ambB;
        float skyR, skyG, skyB;

        if (sunY > 0.15f) {
            float dayFactor = Math.min(1.0f, (sunY - 0.15f) / 0.4f);
            sunR = 1.0f;
            sunG = 0.85f + 0.15f * dayFactor;
            sunB = 0.60f + 0.35f * dayFactor;
            sunInt = 0.65f + 0.30f * dayFactor;

            ambR = 0.35f + 0.10f * dayFactor;
            ambG = 0.38f + 0.10f * dayFactor;
            ambB = 0.42f + 0.10f * dayFactor;

            skyR = 0.75f - 0.27f * dayFactor;
            skyG = 0.60f + 0.15f * dayFactor;
            skyB = 0.70f + 0.25f * dayFactor;
        } else if (sunY > -0.10f) {
            float twi = (sunY + 0.10f) / 0.25f;
            sunR = 1.0f;
            sunG = 0.55f * twi;
            sunB = 0.20f * twi;
            sunInt = 0.45f * twi + 0.15f;

            ambR = 0.22f + 0.13f * twi;
            ambG = 0.20f + 0.18f * twi;
            ambB = 0.25f + 0.17f * twi;

            skyR = 0.12f + 0.70f * twi;
            skyG = 0.14f + 0.40f * twi;
            skyB = 0.24f + 0.40f * twi;
        } else {
            sunR = 0.45f;
            sunG = 0.55f;
            sunB = 0.80f;
            sunInt = 0.28f;
            sunX = -sunX;
            sunY = Math.max(0.35f, -sunY * 0.6f);
            sunZ = -sunZ;

            ambR = 0.15f;
            ambG = 0.18f;
            ambB = 0.25f;

            skyR = 0.08f;
            skyG = 0.10f;
            skyB = 0.18f;
        }
        return new DayLighting(sunX, sunY, sunZ, t, sunR, sunG, sunB, sunInt, ambR, ambG, ambB, skyR, skyG, skyB);
    }

    private void recordCommandBuffer(VkCommandBuffer cmd, int imageIndex, ByteBuffer pushBytes,
                                       ByteBuffer skyPush, float windSeconds,
                                       DayLighting lighting, boolean doShot, MemoryStack stack) {
        VkCommandBufferBeginInfo beginInfo = VkCommandBufferBeginInfo.calloc(stack)
                .sType(VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO)
                .flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT);
        check(vkBeginCommandBuffer(cmd, beginInfo), "vkBeginCommandBuffer");

        VkClearValue.Buffer clearValues = VkClearValue.calloc(2, stack);
        clearValues.get(0).color(c -> c.float32(0, lighting.skyR)
                .float32(1, lighting.skyG)
                .float32(2, lighting.skyB)
                .float32(3, 1.0f));
        clearValues.get(1).depthStencil(d -> d.depth(1.0f).stencil(0));
        VkRenderPassBeginInfo passInfo = VkRenderPassBeginInfo.calloc(stack)
                .sType(VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO)
                .renderPass(renderPass)
                .framebuffer(framebuffers[imageIndex])
                .renderArea(r -> r.offset(o -> o.x(0).y(0))
                        .extent(e -> e.width(swapchainW).height(swapchainH)))
                .pClearValues(clearValues);
        vkCmdBeginRenderPass(cmd, passInfo, VK_SUBPASS_CONTENTS_INLINE);

        VkViewport.Buffer viewport = VkViewport.calloc(1, stack)
                .x(0).y(0).width(swapchainW).height(swapchainH).minDepth(0f).maxDepth(1f);
        vkCmdSetViewport(cmd, 0, viewport);
        VkRect2D.Buffer scissor = VkRect2D.calloc(1, stack);
        scissor.get(0).offset(o -> o.x(0).y(0)).extent(e -> e.width(swapchainW).height(swapchainH));
        vkCmdSetScissor(cmd, 0, scissor);

        LongBuffer vb = stack.mallocLong(1);
        vb.put(0, vertexBuffer);
        LongBuffer offsets = stack.mallocLong(1);
        offsets.put(0, 0L);

        // Sky background pass: fullscreen triangle, depth test/write off (pipeline state),
        // drawn first so the scene and HUD overdraw it. The clear color above remains as a
        // fallback underneath. Vertex buffer binding is a dummy — the sky shader reads no
        // attributes; it keeps the draw well-defined on drivers that require a bound buffer.
        vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, skyPipeline);
        vkCmdBindVertexBuffers(cmd, 0, vb, offsets);
        vkCmdPushConstants(cmd, skyPipelineLayout,
                VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT, 0, skyPush);
        vkCmdDraw(cmd, 3, 1, 0, 0);

        vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, graphicsPipeline);
        vkCmdPushConstants(cmd, pipelineLayout, VK_SHADER_STAGE_VERTEX_BIT, 0, pushBytes);
        vkCmdBindVertexBuffers(cmd, 0, vb, offsets);
        vkCmdBindIndexBuffer(cmd, indexBuffer, 0, VK_INDEX_TYPE_UINT32);
        vkCmdDrawIndexed(cmd, indexCount3D, 1, 0, 0, 0);

        if (indexCountHud > 0 && hudPipeline != NULL) {
            Matrix4f ortho = new Matrix4f().ortho(0, swapchainW, 0, swapchainH, -1f, 1f, true);
            float[] mo = new float[16];
            ortho.get(mo);
            ByteBuffer pushHud = stack.malloc(SCENE_PUSH_BYTES);
            var fbh = pushHud.asFloatBuffer();
            fbh.put(mo);
            fbh.put(0f).put(0f).put(1f).put(lighting.timeOfDay);
            fbh.put(0f).put(0f).put(0f).put(0f); // unlit by direct sun
            fbh.put(1f).put(1f).put(1f).put(1f); // ambient 1.0 = fully unlit
            fbh.put(windSeconds).put(0f).put(0f).put(0f); // sway scale 0: HUD must not move
            vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, hudPipeline);
            vkCmdPushConstants(cmd, pipelineLayout, VK_SHADER_STAGE_VERTEX_BIT, 0, pushHud);
            vkCmdDrawIndexed(cmd, indexCountHud, 1, indexCount3D, 0, 0);
        }

        vkCmdEndRenderPass(cmd);
        if (doShot) {
            recordScreenshotCopy(cmd, swapchainImages[imageIndex], stack);
        }
        check(vkEndCommandBuffer(cmd), "vkEndCommandBuffer");
    }

    private void recordScreenshotCopy(VkCommandBuffer cmd, long image, MemoryStack stack) {
        if (screenshotBuffer == NULL) {
            long[] buf = createBuffer((long) swapchainW * swapchainH * 4, VK_BUFFER_USAGE_TRANSFER_DST_BIT,
                    VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
            screenshotBuffer = buf[0];
            screenshotMemory = buf[1];
            shotW = swapchainW;
            shotH = swapchainH;
        }
        VkImageMemoryBarrier.Buffer toTransfer = VkImageMemoryBarrier.calloc(1, stack)
                .sType(VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER)
                .srcAccessMask(VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT)
                .dstAccessMask(VK_ACCESS_TRANSFER_READ_BIT)
                .oldLayout(VK_IMAGE_LAYOUT_PRESENT_SRC_KHR)
                .newLayout(VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL)
                .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                .dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                .image(image)
                .subresourceRange(s -> s
                        .aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                        .baseMipLevel(0)
                        .levelCount(1)
                        .baseArrayLayer(0)
                        .layerCount(1));
        vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT,
                0, null, null, toTransfer);

        VkBufferImageCopy.Buffer region = VkBufferImageCopy.calloc(1, stack)
                .bufferOffset(0)
                .bufferRowLength(0)
                .bufferImageHeight(0)
                .imageSubresource(s -> s
                        .aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                        .mipLevel(0)
                        .baseArrayLayer(0)
                        .layerCount(1))
                .imageOffset(o -> o.x(0).y(0).z(0))
                .imageExtent(e -> e.width(swapchainW).height(swapchainH).depth(1));
        vkCmdCopyImageToBuffer(cmd, image, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, screenshotBuffer, region);

        VkImageMemoryBarrier.Buffer toPresent = VkImageMemoryBarrier.calloc(1, stack)
                .sType(VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER)
                .srcAccessMask(VK_ACCESS_TRANSFER_READ_BIT)
                .dstAccessMask(0)
                .oldLayout(VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL)
                .newLayout(VK_IMAGE_LAYOUT_PRESENT_SRC_KHR)
                .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                .dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                .image(image)
                .subresourceRange(s -> s
                        .aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                        .baseMipLevel(0)
                        .levelCount(1)
                        .baseArrayLayer(0)
                        .layerCount(1));
        vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,
                0, null, null, toPresent);
    }

    /** Must be called after the copy's fence is signaled. BGRA(swizzle)->RGBA PNG via stb. */
    private void saveScreenshot() {
        long bytes = (long) shotW * shotH * 4;
        ByteBuffer rgba = MemoryUtil.memAlloc((int) bytes);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer pData = stack.mallocPointer(1);
            check(vkMapMemory(device, screenshotMemory, 0, bytes, 0, pData), "vkMap screenshot");
            ByteBuffer bgra = pData.getByteBuffer(0, (int) bytes);
            for (int i = 0; i < bytes; i += 4) {
                rgba.put(i, bgra.get(i + 2));
                rgba.put(i + 1, bgra.get(i + 1));
                rgba.put(i + 2, bgra.get(i));
                rgba.put(i + 3, bgra.get(i + 3));
            }
            vkUnmapMemory(device, screenshotMemory);
        }
        boolean ok = STBImageWrite.stbi_write_png(screenshotPath, shotW, shotH, 4, rgba, shotW * 4);
        MemoryUtil.memFree(rgba);
        if (!ok) throw new IllegalStateException("stbi_write_png failed: " + screenshotPath);
        log.info("SCREENSHOT saved: {} ({}x{})", screenshotPath, shotW, shotH);
    }

    private void recreateSwapchain() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer w = stack.mallocInt(1);
            IntBuffer h = stack.mallocInt(1);
            glfwGetFramebufferSize(window, w, h);
            int guard = 0;
            while (w.get(0) == 0 || h.get(0) == 0) {
                if (++guard > 50) return;
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                glfwGetFramebufferSize(window, w, h);
            }
        }
        check(vkDeviceWaitIdle(device), "vkDeviceWaitIdle(recreate)");
        cleanupSwapchain();
        if (commandPool != NULL) {
            vkDestroyCommandPool(device, commandPool, null);
            commandPool = NULL;
        }
        commandBuffers = new VkCommandBuffer[0];
        createSwapchain();
        createImageViews();
        createDepthResources();
        createFramebuffers();
        createCommandPool();
        allocateCommandBuffers();
        log.info("swapchain recreated: {}x{}", swapchainW, swapchainH);
    }

    private void cleanupSwapchain() {
        for (long fb : framebuffers) vkDestroyFramebuffer(device, fb, null);
        framebuffers = new long[0];
        if (depthView != NULL) {
            vkDestroyImageView(device, depthView, null);
            depthView = NULL;
        }
        if (depthImage != NULL) {
            vkDestroyImage(device, depthImage, null);
            depthImage = NULL;
        }
        if (depthMemory != NULL) {
            vkFreeMemory(device, depthMemory, null);
            depthMemory = NULL;
        }
        for (long view : imageViews) vkDestroyImageView(device, view, null);
        imageViews = new long[0];
        if (swapchain != NULL) {
            vkDestroySwapchainKHR(device, swapchain, null);
            swapchain = NULL;
        }
    }

    @Override
    public void resize(int width, int height) {
        framebufferResized = true;
    }

    @Override
    public void cleanup() {
        if (device != null) {
            vkDeviceWaitIdle(device);
            for (int i = 0; i < MAX_FRAMES_IN_FLIGHT; i++) {
                if (renderFinished[i] != NULL) vkDestroySemaphore(device, renderFinished[i], null);
                if (imageAvailable[i] != NULL) vkDestroySemaphore(device, imageAvailable[i], null);
                if (inFlight[i] != NULL) vkDestroyFence(device, inFlight[i], null);
            }
            if (screenshotBuffer != NULL) vkDestroyBuffer(device, screenshotBuffer, null);
            if (screenshotMemory != NULL) vkFreeMemory(device, screenshotMemory, null);
            screenshotBuffer = NULL;
            screenshotMemory = NULL;
            if (commandPool != NULL) vkDestroyCommandPool(device, commandPool, null);
            if (vertexBuffer != NULL) vkDestroyBuffer(device, vertexBuffer, null);
            if (vertexMemory != NULL) vkFreeMemory(device, vertexMemory, null);
            if (indexBuffer != NULL) vkDestroyBuffer(device, indexBuffer, null);
            if (indexMemory != NULL) vkFreeMemory(device, indexMemory, null);
            if (graphicsPipeline != NULL) vkDestroyPipeline(device, graphicsPipeline, null);
            if (hudPipeline != NULL) vkDestroyPipeline(device, hudPipeline, null);
            if (skyPipeline != NULL) vkDestroyPipeline(device, skyPipeline, null);
            graphicsPipeline = NULL;
            hudPipeline = NULL;
            skyPipeline = NULL;
            if (pipelineLayout != NULL) vkDestroyPipelineLayout(device, pipelineLayout, null);
            if (skyPipelineLayout != NULL) vkDestroyPipelineLayout(device, skyPipelineLayout, null);
            skyPipelineLayout = NULL;
            if (renderPass != NULL) vkDestroyRenderPass(device, renderPass, null);
            cleanupSwapchain();
            vkDestroyDevice(device, null);
            device = null;
        }
        if (surface != NULL && instance != null) {
            vkDestroySurfaceKHR(instance, surface, null);
            surface = NULL;
        }
        if (instance != null) {
            vkDestroyInstance(instance, null);
            instance = null;
        }
    }

    @Override
    public String backendName() {
        return "Vulkan+MoltenVK";
    }

    // ---- misc ----

    private static float clamp01(float v) {
        return Math.min(1.0f, Math.max(0.0f, v));
    }

    private void check(int result, String what) {
        if (result == VK_SUCCESS) return;
        if (result == VK_SUBOPTIMAL_KHR) return;
        throw new IllegalStateException(what + " failed: VkResult=" + result);
    }

    public VulkanRenderer() {
    }
}
