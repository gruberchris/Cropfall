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
import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT;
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
import static org.lwjgl.vulkan.VK10.VK_FORMAT_B8G8R8A8_UNORM;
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
import static org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_VIEW_TYPE_2D;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_VIEW_TYPE_2D_ARRAY;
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
import static org.lwjgl.vulkan.VK10.VK_SAMPLE_COUNT_4_BIT;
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
import static org.lwjgl.vulkan.VK10.vkCmdBindDescriptorSets;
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
import static org.lwjgl.vulkan.VK10.vkCreateSampler;
import static org.lwjgl.vulkan.VK10.vkUpdateDescriptorSets;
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
import static org.lwjgl.vulkan.VK10.vkDestroySampler;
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
// --- A1: shadow mapping + offscreen MSAA target + post pass ---
import static org.lwjgl.vulkan.VK10.VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT;
import static org.lwjgl.vulkan.VK10.VK_ACCESS_SHADER_READ_BIT;
import static org.lwjgl.vulkan.VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
import static org.lwjgl.vulkan.VK10.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_SAMPLED_BIT;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
import static org.lwjgl.vulkan.VK10.vkCmdResolveImage;
import static org.lwjgl.vulkan.VK10.vkCreateDescriptorPool;
import static org.lwjgl.vulkan.VK10.vkCreateDescriptorSetLayout;
import static org.lwjgl.vulkan.VK10.vkAllocateDescriptorSets;
import static org.lwjgl.vulkan.VK10.vkDestroyDescriptorPool;
import static org.lwjgl.vulkan.VK10.vkDestroyDescriptorSetLayout;
import static org.lwjgl.vulkan.VK10.vkResetDescriptorPool;
import org.lwjgl.vulkan.VkDescriptorBufferInfo;
import org.lwjgl.vulkan.VkDescriptorImageInfo;
import org.lwjgl.vulkan.VkDescriptorPoolCreateInfo;
import org.lwjgl.vulkan.VkDescriptorSetAllocateInfo;
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding;
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo;
import org.lwjgl.vulkan.VkImageResolve;
import org.lwjgl.vulkan.VkWriteDescriptorSet;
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
import org.chrisgruber.cropfall.client.ui.HudMotion;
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
    /** Sky pass push block: invViewProj + sunDir + horizonColor + zenithColor + cloudParams = 128 B
     *  (A2 clouds added the trailing vec4; still within Vulkan's guaranteed minimum). */
    static final int SKY_PUSH_BYTES = 128;
    /** Shadow pass push block: mat4 lightVP + vec4 windTime = 80 B (under the 128 B guarantee). */
    private static final int SHADOW_PUSH_BYTES = 80;
    /** Post pass push block: vec4 params + vec4 texel = 32 B. */
    private static final int POST_PUSH_BYTES = 32;
    /** Scene UBO (std140): mat4 lightVP @0 + vec4 fogColor @64 + vec4 eyePos @80 = 96 B. */
    private static final int SCENE_UBO_BYTES = 96;
    /** Exponential fog density per world unit (scene fragment stage); capped in-shader at 0.55. */
    private static final float FOG_DENSITY = 0.006f;
    /** Corner vignette strength applied by the post pass (0 = off). */
    private static final float VIGNETTE_STRENGTH = 0.22f;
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

    /**
     * A2 dressing buffers: sized from SetDressingBuilder's worst-case budgets, uploaded only when
     * the farm extent changes (never per-frame). The emissive buffer holds the barn windows drawn
     * in a separate unlit pass so they can glow at night. Package-private for tests.
     */
    static final long DRESSING_VERTEX_BUFFER_SIZE =
            SetDressingBuilder.MAX_DRESSING_QUADS * 4L * VERTEX_FLOATS * Float.BYTES;
    static final long DRESSING_INDEX_BUFFER_SIZE =
            SetDressingBuilder.MAX_DRESSING_QUADS * 6L * Integer.BYTES;
    static final long EMISSIVE_VERTEX_BUFFER_SIZE =
            SetDressingBuilder.MAX_EMISSIVE_QUADS * 4L * VERTEX_FLOATS * Float.BYTES;
    static final long EMISSIVE_INDEX_BUFFER_SIZE =
            SetDressingBuilder.MAX_EMISSIVE_QUADS * 6L * Integer.BYTES;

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
    /** Main render pass (offscreen MSAA target): sky + scene + HUD. */
    private long renderPass = NULL;
    private int depthFormat;
    /** Post render pass (swapchain image): fullscreen tonemap/vignette/FXAA triangle. */
    private long postRenderPass = NULL;
    private long[] mainFramebuffers = new long[0]; // per frame slot: offscreen color + depth
    private long[] postFramebuffers = new long[0]; // per swapchain image
    private long pipelineLayout = NULL;
    private long graphicsPipeline = NULL;
    private long hudPipeline = NULL;
    private long skyPipelineLayout = NULL;
    private long skyPipeline = NULL;

    // --- A1: directional shadow mapping (one map + framebuffer per frame slot) ---
    private long shadowRenderPass = NULL;
    private final long[] shadowImages = new long[MAX_FRAMES_IN_FLIGHT];
    private final long[] shadowMemories = new long[MAX_FRAMES_IN_FLIGHT];
    private final long[] shadowViews = new long[MAX_FRAMES_IN_FLIGHT];
    private final long[] shadowFramebuffers = new long[MAX_FRAMES_IN_FLIGHT];
    private long shadowSampler = NULL;
    private long colorSampler = NULL;
    private long shadowPipelineLayout = NULL;
    private long shadowPipeline = NULL;

    // --- A1: offscreen MSAA color/depth target + resolve target (per frame slot) ---
    private int msaaSamples = 1;
    private final long[] offscreenColorImages = new long[MAX_FRAMES_IN_FLIGHT];
    private final long[] offscreenColorMemories = new long[MAX_FRAMES_IN_FLIGHT];
    private final long[] offscreenColorViews = new long[MAX_FRAMES_IN_FLIGHT];
    private final long[] offscreenDepthImages = new long[MAX_FRAMES_IN_FLIGHT];
    private final long[] offscreenDepthMemories = new long[MAX_FRAMES_IN_FLIGHT];
    private final long[] offscreenDepthViews = new long[MAX_FRAMES_IN_FLIGHT];
    /** Resolve destination, only allocated when msaaSamples > 1; the post pass samples it. */
    private final long[] resolvedColorImages = new long[MAX_FRAMES_IN_FLIGHT];
    private final long[] resolvedColorMemories = new long[MAX_FRAMES_IN_FLIGHT];
    private final long[] resolvedColorViews = new long[MAX_FRAMES_IN_FLIGHT];
    private long postPipelineLayout = NULL;
    private long postPipeline = NULL;

    // --- A1: descriptor sets (scene UBO + shadow sampler per slot; post sampler per slot) ---
    private long sceneDescriptorSetLayout = NULL;
    private long postDescriptorSetLayout = NULL;
    private long sceneDescriptorPool = NULL;
    private long postDescriptorPool = NULL;
    private final long[] sceneSets = new long[MAX_FRAMES_IN_FLIGHT];
    private final long[] postSets = new long[MAX_FRAMES_IN_FLIGHT];
    private final long[] uboBuffers = new long[MAX_FRAMES_IN_FLIGHT];
    private final long[] uboMemories = new long[MAX_FRAMES_IN_FLIGHT];

    // Per-image layout tracking so every barrier and render pass declares the image's ACTUAL
    // current layout (VK_IMAGE_LAYOUT_UNDEFINED == 0 on first use). Recreated images get fresh
    // zeroed arrays; shadow maps live across swapchain recreations and keep their state.
    private final int[] shadowImageLayouts = new int[MAX_FRAMES_IN_FLIGHT];
    private int[] offscreenColorLayouts = new int[MAX_FRAMES_IN_FLIGHT];
    private int[] offscreenDepthLayouts = new int[MAX_FRAMES_IN_FLIGHT];
    private int[] resolvedColorLayouts = new int[MAX_FRAMES_IN_FLIGHT];
    private int[] swapchainImageLayouts = new int[0];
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

    // A2 dressing: static world geometry in its own buffers (rebuilt only on farm-extent change),
    // plus the tiny emissive buffer for barn windows drawn unlit so they glow at night.
    private long dressingVertexBuffer = NULL;
    private long dressingVertexMemory = NULL;
    private long dressingIndexBuffer = NULL;
    private long dressingIndexMemory = NULL;
    private int dressingIndexCount = 0;
    private long emissiveVertexBuffer = NULL;
    private long emissiveVertexMemory = NULL;
    private long emissiveIndexBuffer = NULL;
    private long emissiveIndexMemory = NULL;
    private int emissiveIndexCount = 0;
    /** Farm extent the dressing buffers were last built for (-1 = not yet). */
    private int dressedW = -1;
    private int dressedD = -1;
    /** A2.8 harvest-ghost tracker (render-thread only, updated once per frame in render()). */
    private final CropAnim cropAnim = new CropAnim();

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

    /** Wall-clock nanos of the first rendered frame; gates --screenshot until UI animations settle. */
    private long firstRenderNanos = 0;

    /** How long after the first frame before --screenshot may fire (covers the A3.12 intro fade). */
    private static final long SCREENSHOT_SETTLE_NANOS = 1_500_000_000L;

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
        createShadowResources();
        createDescriptorInfrastructure();
        createSwapchainObjects();
        createPipeline();
        createMeshBuffers();
        createDressingBuffers();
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
        createOffscreenResources();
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
            // A1.4 MSAA: the scene renders into our own 4x offscreen target which is resolved
            // into this (always single-sampled) swapchain image, so surface sample support is
            // irrelevant — what matters is 4x color-attachment support for the format, which
            // every real driver (Metal/RADV/NVIDIA) has wherever COLOR_ATTACHMENT is present.
            // Fallback: 1x target + FXAA in the post pass.
            VkFormatProperties fmtProps = VkFormatProperties.calloc(stack);
            vkGetPhysicalDeviceFormatProperties(physicalDevice, swapchainFormat, fmtProps);
            msaaSamples = (fmtProps.optimalTilingFeatures() & VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT) != 0
                    ? 4 : 1;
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
        // Prefer UNORM over SRGB: the post pass performs the single linear->sRGB encode itself,
        // so a raw-storage format keeps output identical on every driver (no automatic
        // attachment-write or sample decode to reason about). SRGB stays as second choice for
        // surfaces that only offer it; formats.get(0) is the last resort.
        for (int i = 0; i < formats.capacity(); i++) {
            VkSurfaceFormatKHR f = formats.get(i);
            if (f.format() == VK_FORMAT_B8G8R8A8_UNORM && f.colorSpace() == VK_COLOR_SPACE_SRGB_NONLINEAR_KHR) {
                return f;
            }
        }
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
            // Fresh images start life in UNDEFINED layout (the tracker's zero value).
            swapchainImageLayouts = new int[swapchainImages.length];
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
            // depthFormat was resolved by createShadowResources() earlier in init().
            // Main pass renders into the per-slot offscreen target (MSAA when supported), not
            // the swapchain image. initialLayout matches what recordCommandBuffer's pre-pass
            // barriers leave the images in; finalLayout depends on whether a resolve follows:
            // 4x -> TRANSFER_SRC for vkCmdResolveImage, 1x -> SHADER_READ_ONLY for the post pass.
            int colorFinal = msaaSamples > 1
                    ? VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL
                    : VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
            VkAttachmentDescription.Buffer attachments = VkAttachmentDescription.calloc(2, stack);
            attachments.get(0)
                    .format(swapchainFormat)
                    .samples(msaaSamples == 4 ? VK_SAMPLE_COUNT_4_BIT : VK_SAMPLE_COUNT_1_BIT)
                    .loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR)
                    .storeOp(VK_ATTACHMENT_STORE_OP_STORE)
                    .stencilLoadOp(VK_ATTACHMENT_LOAD_OP_DONT_CARE)
                    .stencilStoreOp(VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .initialLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                    .finalLayout(colorFinal);
            attachments.get(1)
                    .format(depthFormat)
                    .samples(msaaSamples == 4 ? VK_SAMPLE_COUNT_4_BIT : VK_SAMPLE_COUNT_1_BIT)
                    .loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR)
                    .storeOp(VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .stencilLoadOp(VK_ATTACHMENT_LOAD_OP_DONT_CARE)
                    .stencilStoreOp(VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .initialLayout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)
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
                            | VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT)
                    .dependencyFlags(VK_DEPENDENCY_BY_REGION_BIT);
            VkRenderPassCreateInfo createInfo = VkRenderPassCreateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO)
                    .pAttachments(attachments)
                    .pSubpasses(subpass)
                    .pDependencies(dependency);
            LongBuffer pPass = stack.mallocLong(1);
            check(vkCreateRenderPass(device, createInfo, null, pPass), "vkCreateRenderPass");
            renderPass = pPass.get(0);

            // Post pass: fullscreen triangle onto the single-sampled swapchain image. The
            // pre-pass barrier leaves it in COLOR_ATTACHMENT_OPTIMAL; finalLayout PRESENT_SRC
            // hands it to vkQueuePresentKHR (and to the screenshot copy's barriers).
            VkAttachmentDescription.Buffer postAtt = VkAttachmentDescription.calloc(1, stack);
            postAtt.get(0)
                    .format(swapchainFormat)
                    .samples(VK_SAMPLE_COUNT_1_BIT)
                    .loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR)
                    .storeOp(VK_ATTACHMENT_STORE_OP_STORE)
                    .stencilLoadOp(VK_ATTACHMENT_LOAD_OP_DONT_CARE)
                    .stencilStoreOp(VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .initialLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                    .finalLayout(VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
            VkAttachmentReference.Buffer postColorRef = VkAttachmentReference.calloc(1, stack)
                    .attachment(0)
                    .layout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
            VkSubpassDescription.Buffer postSubpass = VkSubpassDescription.calloc(1, stack)
                    .pipelineBindPoint(VK_PIPELINE_BIND_POINT_GRAPHICS)
                    .colorAttachmentCount(1)
                    .pColorAttachments(postColorRef);
            VkRenderPassCreateInfo postInfo = VkRenderPassCreateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO)
                    .pAttachments(postAtt)
                    .pSubpasses(postSubpass);
            LongBuffer pPostPass = stack.mallocLong(1);
            check(vkCreateRenderPass(device, postInfo, null, pPostPass), "vkCreateRenderPass (post)");
            postRenderPass = pPostPass.get(0);
        }
    }

    /** Depth-only render pass for the shadow map: clear to 1.0, store, hand off as shader-read. */
    private void createShadowRenderPass() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkAttachmentDescription.Buffer att = VkAttachmentDescription.calloc(1, stack);
            att.get(0)
                    .format(depthFormat)
                    .samples(VK_SAMPLE_COUNT_1_BIT)
                    .loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR)
                    .storeOp(VK_ATTACHMENT_STORE_OP_STORE)
                    .stencilLoadOp(VK_ATTACHMENT_LOAD_OP_DONT_CARE)
                    .stencilStoreOp(VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    // The pre-pass barrier transitions the map into this layout every frame;
                    // first use barriers from UNDEFINED (the tracker's zero value).
                    .initialLayout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)
                    .finalLayout(VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
            VkAttachmentReference depthRef = VkAttachmentReference.calloc(stack)
                    .attachment(0)
                    .layout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL);
            VkSubpassDescription.Buffer subpass = VkSubpassDescription.calloc(1, stack)
                    .pipelineBindPoint(VK_PIPELINE_BIND_POINT_GRAPHICS)
                    .pDepthStencilAttachment(depthRef);
            VkRenderPassCreateInfo createInfo = VkRenderPassCreateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO)
                    .pAttachments(att)
                    .pSubpasses(subpass);
            LongBuffer pPass = stack.mallocLong(1);
            check(vkCreateRenderPass(device, createInfo, null, pPass), "vkCreateRenderPass (shadow)");
            shadowRenderPass = pPass.get(0);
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

    // ---- A1 resource creation: shadow maps, offscreen MSAA target, descriptors ----

    /** 2048² depth-only shadow map + framebuffer per frame slot (one map in flight each). */
    private void createShadowResources() {
        depthFormat = findDepthFormat();
        createShadowRenderPass();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            for (int k = 0; k < MAX_FRAMES_IN_FLIGHT; k++) {
                // SAMPLED usage: the scene fragment stage reads the map through a combined sampler.
                long[] img = createImage(ShadowCamera.MAP_SIZE, ShadowCamera.MAP_SIZE, depthFormat,
                        VK_SAMPLE_COUNT_1_BIT,
                        VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT | VK_IMAGE_USAGE_SAMPLED_BIT,
                        VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
                shadowImages[k] = img[0];
                shadowMemories[k] = img[1];
                shadowViews[k] = createView(shadowImages[k], depthFormat, VK_IMAGE_ASPECT_DEPTH_BIT, 1);
                LongBuffer attachments = stack.mallocLong(1);
                attachments.put(0, shadowViews[k]);
                VkFramebufferCreateInfo fbInfo = VkFramebufferCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO)
                        .renderPass(shadowRenderPass)
                        .pAttachments(attachments)
                        .width(ShadowCamera.MAP_SIZE)
                        .height(ShadowCamera.MAP_SIZE)
                        .layers(1);
                LongBuffer pFb = stack.mallocLong(1);
                check(vkCreateFramebuffer(device, fbInfo, null, pFb), "vkCreateFramebuffer (shadow)");
                shadowFramebuffers[k] = pFb.get(0);
            }
        }
    }

    /** Descriptor set layouts + pools, the two samplers, per-slot UBO buffers and scene sets. */
    private void createDescriptorInfrastructure() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            // Scene layout — set 0: binding 0 UBO (lightVP/fog/eye), binding 1 shadow map sampler.
            VkDescriptorSetLayoutBinding.Buffer sceneBindings =
                    VkDescriptorSetLayoutBinding.calloc(2, stack);
            sceneBindings.get(0)
                    .binding(0)
                    .descriptorType(VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER)
                    .descriptorCount(1)
                    .stageFlags(VK_SHADER_STAGE_FRAGMENT_BIT);
            sceneBindings.get(1)
                    .binding(1)
                    .descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                    .descriptorCount(1)
                    .stageFlags(VK_SHADER_STAGE_FRAGMENT_BIT);
            VkDescriptorSetLayoutCreateInfo sceneLayoutInfo =
                    VkDescriptorSetLayoutCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO)
                            .pBindings(sceneBindings);
            LongBuffer pSceneLayout = stack.mallocLong(1);
            check(vkCreateDescriptorSetLayout(device, sceneLayoutInfo, null, pSceneLayout),
                    "vkCreateDescriptorSetLayout (scene)");
            sceneDescriptorSetLayout = pSceneLayout.get(0);

            // Post layout — set 0: binding 0 offscreen color sampler.
            VkDescriptorSetLayoutBinding.Buffer postBindings =
                    VkDescriptorSetLayoutBinding.calloc(1, stack);
            postBindings.get(0)
                    .binding(0)
                    .descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                    .descriptorCount(1)
                    .stageFlags(VK_SHADER_STAGE_FRAGMENT_BIT);
            VkDescriptorSetLayoutCreateInfo postLayoutInfo =
                    VkDescriptorSetLayoutCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO)
                            .pBindings(postBindings);
            LongBuffer pPostLayout = stack.mallocLong(1);
            check(vkCreateDescriptorSetLayout(device, postLayoutInfo, null, pPostLayout),
                    "vkCreateDescriptorSetLayout (post)");
            postDescriptorSetLayout = pPostLayout.get(0);

            // Separate pools: the post pool is reset+reallocated on swapchain recreate (its sets
            // bind extent-dependent color views) without disturbing the stable scene sets.
            sceneDescriptorPool = createDescriptorPool(stack, 2,
                    new int[]{VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER},
                    new int[]{MAX_FRAMES_IN_FLIGHT, MAX_FRAMES_IN_FLIGHT});
            postDescriptorPool = createDescriptorPool(stack, 2,
                    new int[]{VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER},
                    new int[]{MAX_FRAMES_IN_FLIGHT});

            // Samplers: nearest for the depth map (PCF does its own filtering), linear for color.
            shadowSampler = createSampler(stack, org.lwjgl.vulkan.VK10.VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE,
                    org.lwjgl.vulkan.VK10.VK_FILTER_NEAREST);
            colorSampler = createSampler(stack, org.lwjgl.vulkan.VK10.VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE,
                    org.lwjgl.vulkan.VK10.VK_FILTER_LINEAR);

            // Per-slot host-visible UBOs (lightVP + fog + eye), written once per frame.
            for (int k = 0; k < MAX_FRAMES_IN_FLIGHT; k++) {
                long[] buf = createBuffer(SCENE_UBO_BYTES, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,
                        VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
                uboBuffers[k] = buf[0];
                uboMemories[k] = buf[1];

                VkDescriptorSetAllocateInfo allocInfo = VkDescriptorSetAllocateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO)
                        .descriptorPool(sceneDescriptorPool)
                        .pSetLayouts(stack.longs(sceneDescriptorSetLayout));
                LongBuffer pSet = stack.mallocLong(1);
                check(vkAllocateDescriptorSets(device, allocInfo, pSet), "vkAllocateDescriptorSets (scene)");
                sceneSets[k] = pSet.get(0);

                VkWriteDescriptorSet.Buffer writes = VkWriteDescriptorSet.calloc(2, stack);
                org.lwjgl.vulkan.VkDescriptorBufferInfo.Buffer bufInfo =
                        org.lwjgl.vulkan.VkDescriptorBufferInfo.calloc(1, stack);
                bufInfo.buffer(uboBuffers[k]).offset(0).range(SCENE_UBO_BYTES);
                org.lwjgl.vulkan.VkDescriptorImageInfo.Buffer imgInfo =
                        org.lwjgl.vulkan.VkDescriptorImageInfo.calloc(1, stack);
                imgInfo.sampler(shadowSampler)
                        .imageView(shadowViews[k])
                        // Layout the map is in whenever the scene stage samples it.
                        .imageLayout(VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
                // descriptorCount is NOT auto-derived from pBufferInfo/pImageInfo in LWJGL
                // 3.4.3 (same codegen quirk as VkSubmitInfo.waitSemaphoreCount — see
                // StructAutoCountTest): leaving it 0 makes the write a silent no-op and every
                // sample reads zeros. Set it explicitly on every write.
                writes.get(0)
                        .sType(VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
                        .dstSet(sceneSets[k])
                        .dstBinding(0)
                        .descriptorType(VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER)
                        .descriptorCount(1)
                        .pBufferInfo(bufInfo);
                writes.get(1)
                        .sType(VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
                        .dstSet(sceneSets[k])
                        .dstBinding(1)
                        .descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                        .descriptorCount(1)
                        .pImageInfo(imgInfo);
                vkUpdateDescriptorSets(device, writes, null);
            }
        }
    }

    private long createDescriptorPool(MemoryStack stack, int maxSets, int[] types, int[] counts) {
        org.lwjgl.vulkan.VkDescriptorPoolSize.Buffer sizes =
                org.lwjgl.vulkan.VkDescriptorPoolSize.calloc(types.length, stack);
        for (int i = 0; i < types.length; i++) {
            sizes.get(i).type(types[i]).descriptorCount(counts[i]);
        }
        VkDescriptorPoolCreateInfo poolInfo = VkDescriptorPoolCreateInfo.calloc(stack)
                .sType(VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO)
                .maxSets(maxSets)
                .pPoolSizes(sizes);
        LongBuffer pPool = stack.mallocLong(1);
        check(vkCreateDescriptorPool(device, poolInfo, null, pPool), "vkCreateDescriptorPool");
        return pPool.get(0);
    }

    private long createSampler(MemoryStack stack, int addressing, int filter) {
        org.lwjgl.vulkan.VkSamplerCreateInfo info =
                org.lwjgl.vulkan.VkSamplerCreateInfo.calloc(stack)
                        .sType(org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO)
                        .magFilter(filter)
                        .minFilter(filter)
                        .addressModeU(addressing)
                        .addressModeV(addressing)
                        .addressModeW(addressing)
                        .mipLodBias(0.0f)
                        .anisotropyEnable(false)
                        .maxAnisotropy(1.0f)
                        .compareEnable(false) // plain depth reads; PCF compares in the shader
                        .compareOp(org.lwjgl.vulkan.VK10.VK_COMPARE_OP_ALWAYS)
                        .minLod(0.0f)
                        .maxLod(0.0f)
                        .borderColor(org.lwjgl.vulkan.VK10.VK_BORDER_COLOR_INT_OPAQUE_BLACK)
                        .unnormalizedCoordinates(false);
        LongBuffer pSampler = stack.mallocLong(1);
        check(vkCreateSampler(device, info, null, pSampler), "vkCreateSampler");
        return pSampler.get(0);
    }

    /**
     * Per-slot offscreen color/depth (+ resolve target when MSAA), the main and post framebuffers,
     * and the post descriptor sets. Extent-dependent: runs at init and again on swapchain recreate.
     */
    private void createOffscreenResources() {
        // Brand-new images below start in UNDEFINED layout (the trackers' zero value).
        offscreenColorLayouts = new int[MAX_FRAMES_IN_FLIGHT];
        offscreenDepthLayouts = new int[MAX_FRAMES_IN_FLIGHT];
        resolvedColorLayouts = new int[MAX_FRAMES_IN_FLIGHT];

        int colorUsage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT | VK_IMAGE_USAGE_SAMPLED_BIT;
        if (msaaSamples > 1) {
            colorUsage |= VK_IMAGE_USAGE_TRANSFER_SRC_BIT; // vkCmdResolveImage source
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            mainFramebuffers = new long[MAX_FRAMES_IN_FLIGHT];
            for (int k = 0; k < MAX_FRAMES_IN_FLIGHT; k++) {
                long[] c = createImage(swapchainW, swapchainH, swapchainFormat,
                        msaaSamples == 4 ? VK_SAMPLE_COUNT_4_BIT : VK_SAMPLE_COUNT_1_BIT,
                        colorUsage, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
                offscreenColorImages[k] = c[0];
                offscreenColorMemories[k] = c[1];
                offscreenColorViews[k] = createView(offscreenColorImages[k], swapchainFormat,
                        VK_IMAGE_ASPECT_COLOR_BIT, msaaSamples);

                long[] d = createImage(swapchainW, swapchainH, depthFormat,
                        msaaSamples == 4 ? VK_SAMPLE_COUNT_4_BIT : VK_SAMPLE_COUNT_1_BIT,
                        VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
                offscreenDepthImages[k] = d[0];
                offscreenDepthMemories[k] = d[1];
                offscreenDepthViews[k] = createView(offscreenDepthImages[k], depthFormat,
                        VK_IMAGE_ASPECT_DEPTH_BIT, msaaSamples);

                if (msaaSamples > 1) {
                    long[] r = createImage(swapchainW, swapchainH, swapchainFormat, VK_SAMPLE_COUNT_1_BIT,
                            VK_IMAGE_USAGE_TRANSFER_DST_BIT | VK_IMAGE_USAGE_SAMPLED_BIT,
                            VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
                    resolvedColorImages[k] = r[0];
                    resolvedColorMemories[k] = r[1];
                    resolvedColorViews[k] = createView(resolvedColorImages[k], swapchainFormat,
                            VK_IMAGE_ASPECT_COLOR_BIT, 1);
                }

                LongBuffer attachments = stack.mallocLong(2);
                attachments.put(0, offscreenColorViews[k]);
                attachments.put(1, offscreenDepthViews[k]);
                VkFramebufferCreateInfo fbInfo = VkFramebufferCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO)
                        .renderPass(renderPass)
                        .pAttachments(attachments)
                        .width(swapchainW)
                        .height(swapchainH)
                        .layers(1);
                LongBuffer pFb = stack.mallocLong(1);
                check(vkCreateFramebuffer(device, fbInfo, null, pFb), "vkCreateFramebuffer (main)");
                mainFramebuffers[k] = pFb.get(0);
            }

            postFramebuffers = new long[imageViews.length];
            for (int i = 0; i < imageViews.length; i++) {
                LongBuffer attachments = stack.mallocLong(1);
                attachments.put(0, imageViews[i]);
                VkFramebufferCreateInfo fbInfo = VkFramebufferCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO)
                        .renderPass(postRenderPass)
                        .pAttachments(attachments)
                        .width(swapchainW)
                        .height(swapchainH)
                        .layers(1);
                LongBuffer pFb = stack.mallocLong(1);
                check(vkCreateFramebuffer(device, fbInfo, null, pFb), "vkCreateFramebuffer (post)");
                postFramebuffers[i] = pFb.get(0);
            }
        }
        allocatePostDescriptorSets();
    }

    /** (Re)binds the post sets to this extent's color views; resets the post pool first. */
    private void allocatePostDescriptorSets() {
        check(vkResetDescriptorPool(device, postDescriptorPool, 0), "vkResetDescriptorPool (post)");
        try (MemoryStack stack = MemoryStack.stackPush()) {
            for (int k = 0; k < MAX_FRAMES_IN_FLIGHT; k++) {
                VkDescriptorSetAllocateInfo allocInfo = VkDescriptorSetAllocateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO)
                        .descriptorPool(postDescriptorPool)
                        .pSetLayouts(stack.longs(postDescriptorSetLayout));
                LongBuffer pSet = stack.mallocLong(1);
                check(vkAllocateDescriptorSets(device, allocInfo, pSet), "vkAllocateDescriptorSets (post)");
                postSets[k] = pSet.get(0);

                long colorView = msaaSamples > 1 ? resolvedColorViews[k] : offscreenColorViews[k];
                org.lwjgl.vulkan.VkDescriptorImageInfo.Buffer imgInfo =
                        org.lwjgl.vulkan.VkDescriptorImageInfo.calloc(1, stack);
                imgInfo.sampler(colorSampler)
                        .imageView(colorView)
                        .imageLayout(VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
                VkWriteDescriptorSet.Buffer w = VkWriteDescriptorSet.calloc(1, stack)
                        .sType(VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
                        .dstSet(postSets[k])
                        .dstBinding(0)
                        .descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                        .descriptorCount(1) // not auto-derived in LWJGL 3.4.3 (see scene writes)
                        .pImageInfo(imgInfo);
                vkUpdateDescriptorSets(device, w, null);
            }
        }
    }

    private long[] createImage(int width, int height, int format, int samples, int usage, int memoryProps) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkImageCreateInfo imageInfo = VkImageCreateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO)
                    .imageType(VK_IMAGE_TYPE_2D)
                    .format(format)
                    .extent(e -> e.width(width).height(height).depth(1))
                    .mipLevels(1)
                    .arrayLayers(1)
                    .samples(samples)
                    .tiling(VK_IMAGE_TILING_OPTIMAL)
                    .usage(usage)
                    .sharingMode(VK_SHARING_MODE_EXCLUSIVE)
                    .initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
            LongBuffer pImage = stack.mallocLong(1);
            check(vkCreateImage(device, imageInfo, null, pImage), "vkCreateImage");
            long image = pImage.get(0);
            VkMemoryRequirements memReq = VkMemoryRequirements.calloc(stack);
            vkGetImageMemoryRequirements(device, image, memReq);
            VkMemoryAllocateInfo allocInfo = VkMemoryAllocateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
                    .allocationSize(memReq.size())
                    .memoryTypeIndex(findMemoryType(memReq.memoryTypeBits(), memoryProps));
            LongBuffer pMem = stack.mallocLong(1);
            check(vkAllocateMemory(device, allocInfo, null, pMem), "vkAllocateImage memory");
            long memory = pMem.get(0);
            check(vkBindImageMemory(device, image, memory, 0), "vkBindImageMemory");
            return new long[]{image, memory};
        }
    }

    /**
     * Image view for the given aspect. Multisampled images MUST use VK_IMAGE_VIEW_TYPE_2D_ARRAY
     * (layerCount 1) per the Vulkan spec — a 2D view on a 4x target is invalid; drivers without
     * a validation layer accept it silently and then render/resolve nothing (black screen).
     */
    private long createView(long image, int format, int aspectMask, int samples) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkImageViewCreateInfo viewInfo = VkImageViewCreateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO)
                    .image(image)
                    .viewType(samples > 1 ? VK_IMAGE_VIEW_TYPE_2D_ARRAY : VK_IMAGE_VIEW_TYPE_2D)
                    .format(format)
                    .subresourceRange(s -> s
                            .aspectMask(aspectMask)
                            .baseMipLevel(0)
                            .levelCount(1)
                            .baseArrayLayer(0)
                            .layerCount(1));
            LongBuffer pView = stack.mallocLong(1);
            check(vkCreateImageView(device, viewInfo, null, pView), "vkCreateImageView");
            return pView.get(0);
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
                // A3 alpha channel: the vertex format's trailing float (offset 9*4=36 B) is a new
                // location-3 attribute. Opaque geometry writes 1.0; motion-driven HUD quads, labels
                // and ripple rings write less and blend via the attachment state below.
                VkVertexInputAttributeDescription.Buffer attrs = VkVertexInputAttributeDescription.calloc(4, stack);
                attrs.get(0).binding(0).location(0).format(VK_FORMAT_R32G32B32_SFLOAT).offset(0);
                attrs.get(1).binding(0).location(1).format(VK_FORMAT_R32G32B32_SFLOAT).offset(3 * Float.BYTES);
                attrs.get(2).binding(0).location(2).format(VK_FORMAT_R32G32B32_SFLOAT).offset(6 * Float.BYTES);
                attrs.get(3).binding(0).location(3).format(org.lwjgl.vulkan.VK12.VK_FORMAT_R32_SFLOAT).offset(9 * Float.BYTES);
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
                                // A3 alpha blending: standard src-over. Every opaque emitter writes
                                // alpha 1.0, so scene/dressing pixels are unchanged; only motion-driven
                                // HUD quads, floating labels and ripple rings actually blend. Both the
                                // scene and HUD pipelines are created from this same attachment state.
                                .blendEnable(true)
                                .srcColorBlendFactor(org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_SRC_ALPHA)
                                .dstColorBlendFactor(org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA)
                                .colorBlendOp(org.lwjgl.vulkan.VK10.VK_BLEND_OP_ADD)
                                .srcAlphaBlendFactor(org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ONE)
                                .dstAlphaBlendFactor(org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ZERO)
                                .alphaBlendOp(org.lwjgl.vulkan.VK10.VK_BLEND_OP_ADD)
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
                        .stageFlags(VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT)
                        .offset(0)
                        .size(SCENE_PUSH_BYTES);
                // A1: the fragment stage now reads the push block (lighting/shadow/fog inputs)
                // and set 0 (scene UBO + shadow map), so both pipelines sharing this layout —
                // scene and HUD — declare the descriptor set. The frame's scene set stays bound
                // across the HUD draw because both pipelines use this same layout object.
                VkPipelineLayoutCreateInfo layoutInfo = VkPipelineLayoutCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO)
                        .pPushConstantRanges(pushRange)
                        .pSetLayouts(stack.longs(sceneDescriptorSetLayout));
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
        createShadowPipeline();
        createPostPipeline();
        createSkyPipeline();
    }

    /**
     * Shadow-map pipeline: depth-only pass over the scene mesh from the light's point of view.
     * Same vertex input as the scene (the shader only reads position), no culling (crop models
     * are two-sided cross-quads), push block = mat4 lightVP + vec4 windTime (80 B, vertex stage).
     */
    private void createShadowPipeline() {
        ByteBuffer vertSpv = null;
        ByteBuffer fragSpv = null;
        try {
            vertSpv = ShaderLoader.compileShadowVertex();
            fragSpv = ShaderLoader.compileShadowFragment();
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

                VkVertexInputBindingDescription.Buffer binding = VkVertexInputBindingDescription.calloc(1, stack)
                        .binding(0)
                        .stride(VERTEX_FLOATS * Float.BYTES)
                        .inputRate(org.lwjgl.vulkan.VK10.VK_VERTEX_INPUT_RATE_VERTEX);
                // The shadow vertex stage consumes only location 0 (position); the extra
                // attribute descriptions are ignored by the shader, which keeps one shared
                // vertex buffer layout for every mesh-drawing pipeline. Descriptions must still
                // match the buffer's real stride/offsets (A3: trailing alpha at 9*4 B).
                VkVertexInputAttributeDescription.Buffer attrs = VkVertexInputAttributeDescription.calloc(4, stack);
                attrs.get(0).binding(0).location(0).format(VK_FORMAT_R32G32B32_SFLOAT).offset(0);
                attrs.get(1).binding(0).location(1).format(VK_FORMAT_R32G32B32_SFLOAT).offset(3 * Float.BYTES);
                attrs.get(2).binding(0).location(2).format(VK_FORMAT_R32G32B32_SFLOAT).offset(6 * Float.BYTES);
                attrs.get(3).binding(0).location(3).format(org.lwjgl.vulkan.VK12.VK_FORMAT_R32_SFLOAT).offset(9 * Float.BYTES);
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
                        .depthBiasEnable(false) // bias lives in the scene fragment shader's PCF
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
                // The shadow fragment stage declares no outputs; the render pass has no color
                // attachment, so the write mask is empty.
                VkPipelineColorBlendAttachmentState.Buffer blendAttachment =
                        VkPipelineColorBlendAttachmentState.calloc(1, stack)
                                .blendEnable(false)
                                .colorWriteMask(0);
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
                        .size(SHADOW_PUSH_BYTES);
                VkPipelineLayoutCreateInfo layoutInfo = VkPipelineLayoutCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO)
                        .pPushConstantRanges(pushRange);
                LongBuffer pLayout = stack.mallocLong(1);
                check(vkCreatePipelineLayout(device, layoutInfo, null, pLayout),
                        "vkCreatePipelineLayout (shadow)");
                shadowPipelineLayout = pLayout.get(0);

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
                        .layout(shadowPipelineLayout)
                        .renderPass(shadowRenderPass)
                        .subpass(0)
                        .basePipelineHandle(NULL)
                        .basePipelineIndex(-1);
                LongBuffer pPipeline = stack.mallocLong(1);
                check(vkCreateGraphicsPipelines(device, NULL, pipelineInfo, null, pPipeline),
                        "vkCreateGraphicsPipelines (shadow)");
                shadowPipeline = pPipeline.get(0);
                vkDestroyShaderModule(device, vertModule, null);
                vkDestroyShaderModule(device, fragModule, null);
            }
        } finally {
            if (vertSpv != null) MemoryUtil.memFree(vertSpv);
            if (fragSpv != null) MemoryUtil.memFree(fragSpv);
        }
    }

    /**
     * Post-process pipeline: fullscreen triangle onto the swapchain image. No vertex input, no
     * depth; set 0 binds the offscreen color sampler, push block carries FXAA/vignette params
     * and texel size (32 B, fragment stage).
     */
    private void createPostPipeline() {
        ByteBuffer vertSpv = null;
        ByteBuffer fragSpv = null;
        try {
            vertSpv = ShaderLoader.compilePostVertex();
            fragSpv = ShaderLoader.compilePostFragment();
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
                VkPushConstantRange.Buffer pushRange = VkPushConstantRange.calloc(1, stack)
                        .stageFlags(VK_SHADER_STAGE_FRAGMENT_BIT)
                        .offset(0)
                        .size(POST_PUSH_BYTES);
                VkPipelineLayoutCreateInfo layoutInfo = VkPipelineLayoutCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO)
                        .pPushConstantRanges(pushRange)
                        .pSetLayouts(stack.longs(postDescriptorSetLayout));
                LongBuffer pLayout = stack.mallocLong(1);
                check(vkCreatePipelineLayout(device, layoutInfo, null, pLayout),
                        "vkCreatePipelineLayout (post)");
                postPipelineLayout = pLayout.get(0);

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
                        .layout(postPipelineLayout)
                        .renderPass(postRenderPass)
                        .subpass(0)
                        .basePipelineHandle(NULL)
                        .basePipelineIndex(-1);
                LongBuffer pPipeline = stack.mallocLong(1);
                check(vkCreateGraphicsPipelines(device, NULL, pipelineInfo, null, pPipeline),
                        "vkCreateGraphicsPipelines (post)");
                postPipeline = pPipeline.get(0);
                vkDestroyShaderModule(device, vertModule, null);
                vkDestroyShaderModule(device, fragModule, null);
            }
        } finally {
            if (vertSpv != null) MemoryUtil.memFree(vertSpv);
            if (fragSpv != null) MemoryUtil.memFree(fragSpv);
        }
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

    /** A2 dressing + emissive buffers: device-level like the mesh buffers (extent-independent). */
    private void createDressingBuffers() {
        long[] vb = createBuffer(DRESSING_VERTEX_BUFFER_SIZE, VK_BUFFER_USAGE_VERTEX_BUFFER_BIT,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
        dressingVertexBuffer = vb[0];
        dressingVertexMemory = vb[1];
        long[] ib = createBuffer(DRESSING_INDEX_BUFFER_SIZE, VK_BUFFER_USAGE_INDEX_BUFFER_BIT,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
        dressingIndexBuffer = ib[0];
        dressingIndexMemory = ib[1];
        long[] evb = createBuffer(EMISSIVE_VERTEX_BUFFER_SIZE, VK_BUFFER_USAGE_VERTEX_BUFFER_BIT,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
        emissiveVertexBuffer = evb[0];
        emissiveVertexMemory = evb[1];
        long[] eib = createBuffer(EMISSIVE_INDEX_BUFFER_SIZE, VK_BUFFER_USAGE_INDEX_BUFFER_BIT,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
        emissiveIndexBuffer = eib[0];
        emissiveIndexMemory = eib[1];
    }

    /**
     * Uploads the static dressing geometry when the farm extent changes (expansion), and refreshes
     * the tiny barn-window mesh every frame so its day-glass -> warm-glow lerp can follow night.
     */
    private void ensureDressingUploaded(FarmState farm) {
        if (farm.width != dressedW || farm.depth != dressedD) {
            FarmMeshBuilder.MeshData dressing = SetDressingBuilder.build(farm);
            uploadToBuffer(dressingVertexMemory, dressing.vertices());
            uploadToBuffer(dressingIndexMemory, dressing.indices());
            dressingIndexCount = dressing.indices().length;
            dressedW = farm.width;
            dressedD = farm.depth;
        }
    }

    /** Per-frame window refresh: geometry is 3 quads, so re-uploading it costs nothing. */
    private void uploadWindows(FarmState farm, float night) {
        FarmMeshBuilder.MeshData windows = SetDressingBuilder.buildWindows(farm, night);
        uploadToBuffer(emissiveVertexMemory, windows.vertices());
        uploadToBuffer(emissiveIndexMemory, windows.indices());
        emissiveIndexCount = windows.indices().length;
    }

    /** Host-visible coherent upload following the vkMapMemory pattern of uploadCombinedMesh. */
    private void uploadToBuffer(long memory, float[] data) {
        long bytes = (long) data.length * Float.BYTES;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer pData = stack.mallocPointer(1);
            check(vkMapMemory(device, memory, 0, bytes, 0, pData), "vkMap dressing vertex");
            pData.getByteBuffer(0, (int) bytes).asFloatBuffer().put(data);
            vkUnmapMemory(device, memory);
        }
    }

    private void uploadToBuffer(long memory, int[] data) {
        long bytes = (long) data.length * Integer.BYTES;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer pData = stack.mallocPointer(1);
            check(vkMapMemory(device, memory, 0, bytes, 0, pData), "vkMap dressing index");
            pData.getByteBuffer(0, (int) bytes).asIntBuffer().put(data);
            vkUnmapMemory(device, memory);
        }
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
                    .commandBufferCount(postFramebuffers.length);
            PointerBuffer pBuffers = stack.mallocPointer(postFramebuffers.length);
            check(vkAllocateCommandBuffers(device, allocInfo, pBuffers), "vkAllocateCommandBuffers");
            commandBuffers = new VkCommandBuffer[postFramebuffers.length];
            for (int i = 0; i < postFramebuffers.length; i++) {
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

    /**
     * A3.12: projects every live floating label from world space into swapchain pixels for the HUD
     * pass. Labels behind the camera (clip w &lt;= 0) are skipped — drawing them mirrored would put
     * "+1 WHEAT" over the wrong plot. Returns null when there is nothing to draw so build() can
     * skip the label section entirely.
     */
    private List<HudBuilder.ScreenLabel> projectLabels(HudMotion motion, Matrix4f vp) {
        if (motion == null) return null;
        int n = motion.activeLabelCount();
        if (n == 0) return null;
        List<HudBuilder.ScreenLabel> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            float[] px = Camera.projectToScreen(motion.labelWx(i), motion.labelWy(i), motion.labelWz(i),
                    vp, swapchainW, swapchainH);
            if (px == null) continue; // behind the camera
            out.add(new HudBuilder.ScreenLabel(motion.labelText(i), px[0], px[1],
                    motion.labelR(i), motion.labelG(i), motion.labelB(i), motion.labelAlpha(i)));
        }
        return out.isEmpty() ? null : out;
    }

    @Override
    public void render(FarmState farm, Camera camera, InputState input, EffectManager effects,
                       HudMotion motion, int fbW, int fbH, int selX, int selZ, long nowMillis) {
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

            // A2.8: diff plot states for harvest ghosts before building this frame's mesh.
            cropAnim.update(farm, nowMillis);
            ensureDressingUploaded(farm);
            int hoverX = (input != null) ? input.hoverX : -1;
            int hoverZ = (input != null) ? input.hoverZ : -1;
            // Hoisted above the HUD build: A3.12 floating labels are projected with this exact
            // view-projection (the same one pickRay inverts), so a label sits on its plot no
            // matter how the camera moves. Swapchain dims, not framebuffer dims — the HUD lays
            // out and is rasterized in swapchain space.
            float aspect = (float) swapchainW / Math.max(1, swapchainH);
            Matrix4f mvp = camera.viewProjection(aspect);
            var mesh3D = FarmMeshBuilder.build(farm, selX, selZ, hoverX, hoverZ, effects,
                    cropAnim.activeGhosts(nowMillis), nowMillis);
            var meshHud = (input != null)
                    ? HudBuilder.build(swapchainW, swapchainH, farm, input, nowMillis,
                            motion, projectLabels(motion, mvp))
                    : null;
            uploadCombinedMesh(mesh3D, meshHud);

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
            // ambient.w = 0: lit scene (the fragment stage's unlit flag stays 1 for HUD only).
            fb.put(lighting.ambR).put(lighting.ambG).put(lighting.ambB).put(0.0f);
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
            // A2 clouds: x = wind time (seconds), y = coverage, z = sun visibility (warmth tint).
            sb.put(windSeconds).put(0.5f).put(sunVis).put(0.0f);

            // Barn windows glow warm as night takes over (same `night` factor the sky uses).
            uploadWindows(farm, night);

            // ---- A1 shadow + post uniforms (this frame's slot) ----
            int slot = currentFrame;
            // Light direction is the EFFECTIVE one from calculateDayLighting (the moon branch
            // flips it at night), so crop shadows follow whichever body lights the scene.
            float skirtHalf = Math.max(farm.width, farm.depth) * FarmMeshBuilder.PITCH / 2f + 1.5f;
            Matrix4f lightVP = ShadowCamera.viewProjection(lighting.sunX, lighting.sunY, lighting.sunZ,
                    ShadowCamera.boundingRadius(skirtHalf));
            float[] lv = new float[16];
            lightVP.get(lv);

            // Fog color: the same horizon formula the sky pass uses, so fog and sky agree.
            float fogR = Math.min(1.0f, lighting.skyR() * 1.35f + 0.04f);
            float fogG = Math.min(1.0f, lighting.skyG() * 1.28f + 0.04f);
            float fogB = Math.min(1.0f, lighting.skyB() * 1.18f + 0.05f);

            // Scene UBO: lightVP + fog + eye. The slot's fence was waited on at the top of this
            // method, so no GPU work can still be reading this frame's UBO.
            PointerBuffer pData = stack.mallocPointer(1);
            check(vkMapMemory(device, uboMemories[slot], 0, SCENE_UBO_BYTES, 0, pData), "vkMap scene UBO");
            var u = pData.getByteBuffer(0, SCENE_UBO_BYTES).asFloatBuffer();
            u.put(lv);
            u.put(fogR).put(fogG).put(fogB).put(FOG_DENSITY);
            u.put(eye.x).put(eye.y).put(eye.z).put(0.0f);
            vkUnmapMemory(device, uboMemories[slot]);

            ByteBuffer shadowPush = stack.malloc(SHADOW_PUSH_BYTES);
            var shb = shadowPush.asFloatBuffer();
            shb.put(lv);
            shb.put(windSeconds).put(0.0f).put(0.0f).put(0.0f); // sway scale fixed at 1

            ByteBuffer postPush = stack.malloc(POST_PUSH_BYTES);
            var pb = postPush.asFloatBuffer();
            pb.put(msaaSamples > 1 ? 0.0f : 1.0f) // FXAA only when there is no MSAA
                    .put(VIGNETTE_STRENGTH).put(0.0f).put(0.0f);
            pb.put(1.0f / swapchainW).put(1.0f / swapchainH).put(0.0f).put(0.0f);

            // Emissive pass (barn windows): same layout as the scene push, but ambient.w = 1
            // selects the fragment stage's unlit branch so the window color passes through and
            // glows regardless of scene lighting; sway is pinned to 0 (windows don't move).
            ByteBuffer emissivePush = stack.malloc(SCENE_PUSH_BYTES);
            var epb = emissivePush.asFloatBuffer();
            epb.put(m);
            epb.put(lighting.sunX).put(lighting.sunY).put(lighting.sunZ).put(lighting.timeOfDay);
            epb.put(lighting.sunR).put(lighting.sunG).put(lighting.sunB).put(lighting.sunIntensity);
            epb.put(1.0f).put(1.0f).put(1.0f).put(1.0f); // ambient.w = 1: unlit pass-through
            epb.put(windSeconds).put(0.0f).put(0.0f).put(0.0f);

            renderCalls++;
            if (renderCalls == 1) firstRenderNanos = System.nanoTime();
            // The screenshot aid must capture a SETTLED UI: A3.12's intro fade runs ~0.6 s of
            // session time, and at high frame rates the old "frame 20" gate fired mid-fade — the
            // PNG caught a half-transparent HUD that looks like a blending bug but is just the
            // animation in progress. Wall-clock settle time bounds it at any frame rate (session
            // dt is clamped to <= 0.1 s/frame, so session time never runs ahead of wall time).
            boolean settled = System.nanoTime() - firstRenderNanos >= SCREENSHOT_SETTLE_NANOS;
            boolean doShot = screenshotPath != null && !screenshotDone
                    && renderCalls >= 20 && settled;
            if (doShot) {
                log.info("SHOT frame: imageIndex={} renderPass=0x{} fb=0x{} img=0x{} pipe=0x{} idxCount={} extent={}x{}",
                        imageIndex, Long.toHexString(postRenderPass),
                        Long.toHexString(postFramebuffers[imageIndex]),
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
            recordCommandBuffer(cmd, imageIndex, slot, pushBytes, skyPush, shadowPush, postPush,
                    emissivePush, windSeconds, lighting, doShot, stack);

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
        // HudBuilder.MAX_HUD_QUADS; FarmMeshBuilder's emitters don't bounds-check (HudBuilder's do,
        // in emitQuad2D). A breach means a budget constant drifted from what the emitters actually
        // write — fail loudly with exact numbers instead of mapping memory past the allocation
        // (UB) or crashing mid-frame.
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

    private void recordCommandBuffer(VkCommandBuffer cmd, int imageIndex, int slot,
                                       ByteBuffer pushBytes, ByteBuffer skyPush,
                                       ByteBuffer shadowPush, ByteBuffer postPush,
                                       ByteBuffer emissivePush,
                                       float windSeconds, DayLighting lighting, boolean doShot,
                                       MemoryStack stack) {
        VkCommandBufferBeginInfo beginInfo = VkCommandBufferBeginInfo.calloc(stack)
                .sType(VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO)
                .flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT);
        check(vkBeginCommandBuffer(cmd, beginInfo), "vkBeginCommandBuffer");

        LongBuffer vb = stack.mallocLong(1);
        vb.put(0, vertexBuffer);
        LongBuffer offsets = stack.mallocLong(1);
        offsets.put(0, 0L);

        // ---- Pass 1: shadow map (depth-only render of the scene mesh from the light) ----
        // The tracker holds each image's actual layout; first use barriers from UNDEFINED.
        imageBarrier(cmd, stack, shadowImages[slot], VK_IMAGE_ASPECT_DEPTH_BIT,
                shadowImageLayouts[slot], VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL,
                VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, 0,
                VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT | VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT,
                VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT);
        shadowImageLayouts[slot] = VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL;

        VkClearValue.Buffer shadowClear = VkClearValue.calloc(1, stack);
        shadowClear.get(0).depthStencil(d -> d.depth(1.0f).stencil(0));
        VkRenderPassBeginInfo shadowPassInfo = VkRenderPassBeginInfo.calloc(stack)
                .sType(VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO)
                .renderPass(shadowRenderPass)
                .framebuffer(shadowFramebuffers[slot])
                .renderArea(r -> r.offset(o -> o.x(0).y(0))
                        .extent(e -> e.width(ShadowCamera.MAP_SIZE).height(ShadowCamera.MAP_SIZE)))
                .pClearValues(shadowClear);
        vkCmdBeginRenderPass(cmd, shadowPassInfo, VK_SUBPASS_CONTENTS_INLINE);
        setViewportScissor(cmd, stack, 0, 0, ShadowCamera.MAP_SIZE, ShadowCamera.MAP_SIZE);
        vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, shadowPipeline);
        vkCmdBindVertexBuffers(cmd, 0, vb, offsets);
        vkCmdBindIndexBuffer(cmd, indexBuffer, 0, VK_INDEX_TYPE_UINT32);
        // LWJGL convenience overload: size is derived from the buffer's remaining().
        vkCmdPushConstants(cmd, shadowPipelineLayout, VK_SHADER_STAGE_VERTEX_BIT, 0, shadowPush);
        // Scene portion only — the HUD lives in pixel space and would garbage the map.
        vkCmdDrawIndexed(cmd, indexCount3D, 1, 0, 0, 0);
        vkCmdEndRenderPass(cmd);
        shadowImageLayouts[slot] = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL; // finalLayout

        // Depth writes -> fragment-stage reads in the main pass (layout unchanged, sync only).
        imageBarrier(cmd, stack, shadowImages[slot], VK_IMAGE_ASPECT_DEPTH_BIT,
                VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT | VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT,
                VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT,
                VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);

        // ---- Pass 2: sky + scene + HUD into the offscreen (MSAA) target ----
        imageBarrier(cmd, stack, offscreenColorImages[slot], VK_IMAGE_ASPECT_COLOR_BIT,
                offscreenColorLayouts[slot], VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, 0,
                VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT, VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT);
        offscreenColorLayouts[slot] = VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
        imageBarrier(cmd, stack, offscreenDepthImages[slot], VK_IMAGE_ASPECT_DEPTH_BIT,
                offscreenDepthLayouts[slot], VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL,
                VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, 0,
                VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT | VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT,
                VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT);
        offscreenDepthLayouts[slot] = VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL;

        // The offscreen buffer holds LINEAR values: the clear color is the sky color decoded,
        // so even a frame where the sky triangle missed a pixel would not flash bright.
        VkClearValue.Buffer clearValues = VkClearValue.calloc(2, stack);
        clearValues.get(0).color(c -> c.float32(0, toLinear(lighting.skyR))
                .float32(1, toLinear(lighting.skyG))
                .float32(2, toLinear(lighting.skyB))
                .float32(3, 1.0f));
        clearValues.get(1).depthStencil(d -> d.depth(1.0f).stencil(0));
        VkRenderPassBeginInfo passInfo = VkRenderPassBeginInfo.calloc(stack)
                .sType(VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO)
                .renderPass(renderPass)
                .framebuffer(mainFramebuffers[slot])
                .renderArea(r -> r.offset(o -> o.x(0).y(0))
                        .extent(e -> e.width(swapchainW).height(swapchainH)))
                .pClearValues(clearValues);
        vkCmdBeginRenderPass(cmd, passInfo, VK_SUBPASS_CONTENTS_INLINE);
        setViewportScissor(cmd, stack, 0, 0, swapchainW, swapchainH);

        // Sky background: fullscreen triangle, depth test/write off (pipeline state), drawn
        // first so the scene and HUD overdraw it. Vertex buffer binding is a dummy — the sky
        // shader reads no attributes; it keeps the draw well-defined on drivers that require
        // a bound buffer.
        vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, skyPipeline);
        vkCmdBindVertexBuffers(cmd, 0, vb, offsets);
        vkCmdPushConstants(cmd, skyPipelineLayout,
                VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT, 0, skyPush);
        vkCmdDraw(cmd, 3, 1, 0, 0);

        // Scene: bind this slot's descriptor set (UBO + shadow map) once; the HUD draw below
        // reuses it because both pipelines share pipelineLayout.
        vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, graphicsPipeline);
        vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, pipelineLayout, 0,
                stack.longs(sceneSets[slot]), null);
        vkCmdPushConstants(cmd, pipelineLayout,
                VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT, 0, pushBytes);
        vkCmdBindVertexBuffers(cmd, 0, vb, offsets);
        vkCmdBindIndexBuffer(cmd, indexBuffer, 0, VK_INDEX_TYPE_UINT32);
        vkCmdDrawIndexed(cmd, indexCount3D, 1, 0, 0, 0);

        // A2 dressing: static world geometry (fence/pond/barn/trees...) in its own buffers, drawn
        // with the SAME pipeline + scene push constants + descriptor set as the crops — only the
        // VBO/IBO pair changes. Depth testing handles occlusion against the scene naturally.
        if (dressingIndexCount > 0) {
            LongBuffer dvb = stack.mallocLong(1);
            dvb.put(0, dressingVertexBuffer);
            vkCmdBindVertexBuffers(cmd, 0, dvb, offsets);
            vkCmdBindIndexBuffer(cmd, dressingIndexBuffer, 0, VK_INDEX_TYPE_UINT32);
            vkCmdDrawIndexed(cmd, dressingIndexCount, 1, 0, 0, 0);
        }

        // Emissive pass (barn windows): unlit push constants (ambient.w = 1) so the glass color
        // passes through and glows at night; rebinds its own tiny VBO/IBO.
        if (emissiveIndexCount > 0) {
            LongBuffer evb = stack.mallocLong(1);
            evb.put(0, emissiveVertexBuffer);
            vkCmdBindVertexBuffers(cmd, 0, evb, offsets);
            vkCmdBindIndexBuffer(cmd, emissiveIndexBuffer, 0, VK_INDEX_TYPE_UINT32);
            vkCmdPushConstants(cmd, pipelineLayout,
                    VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT, 0, emissivePush);
            vkCmdDrawIndexed(cmd, emissiveIndexCount, 1, 0, 0, 0);
        }

        if (indexCountHud > 0 && hudPipeline != NULL) {
            Matrix4f ortho = new Matrix4f().ortho(0, swapchainW, 0, swapchainH, -1f, 1f, true);
            float[] mo = new float[16];
            ortho.get(mo);
            ByteBuffer pushHud = stack.malloc(SCENE_PUSH_BYTES);
            var fbh = pushHud.asFloatBuffer();
            fbh.put(mo);
            fbh.put(0f).put(0f).put(1f).put(lighting.timeOfDay);
            fbh.put(0f).put(0f).put(0f).put(0f); // unlit by direct sun
            fbh.put(1f).put(1f).put(1f).put(1f); // ambient 1.0 + w=1: fragment stage passes through
            fbh.put(windSeconds).put(0f).put(0f).put(0f); // sway scale 0: HUD must not move
            vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, hudPipeline);
            // The dressing and emissive passes above rebind their own VBO/IBO pairs; the HUD's
            // indices live in the COMBINED buffer at firstIndex=indexCount3D, so the scene pair
            // must be rebound here or the draw reads past the end of the last-bound (emissive)
            // index buffer and renders nothing. Regression-pinned by DrawOrderTest.
            vkCmdBindVertexBuffers(cmd, 0, vb, offsets);
            vkCmdBindIndexBuffer(cmd, indexBuffer, 0, VK_INDEX_TYPE_UINT32);
            vkCmdPushConstants(cmd, pipelineLayout,
                    VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT, 0, pushHud);
            vkCmdDrawIndexed(cmd, indexCountHud, 1, indexCount3D, 0, 0);
        }

        vkCmdEndRenderPass(cmd);
        offscreenColorLayouts[slot] = msaaSamples > 1
                ? VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL
                : VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
        offscreenDepthLayouts[slot] = VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL;

        // ---- Resolve (MSAA) + handoff to the post pass ----
        if (msaaSamples > 1) {
            imageBarrier(cmd, stack, offscreenColorImages[slot], VK_IMAGE_ASPECT_COLOR_BIT,
                    VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                    VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT, VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT,
                    VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_READ_BIT);
            imageBarrier(cmd, stack, resolvedColorImages[slot], VK_IMAGE_ASPECT_COLOR_BIT,
                    resolvedColorLayouts[slot], VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                    VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, 0,
                    VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT);
            resolvedColorLayouts[slot] = VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
            VkImageResolve.Buffer region = VkImageResolve.calloc(1, stack)
                    .srcSubresource(s -> s.aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                            .mipLevel(0).baseArrayLayer(0).layerCount(1))
                    .dstSubresource(s -> s.aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                            .mipLevel(0).baseArrayLayer(0).layerCount(1))
                    .extent(e -> e.width(swapchainW).height(swapchainH).depth(1));
            vkCmdResolveImage(cmd, offscreenColorImages[slot], VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                    resolvedColorImages[slot], VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, region);
            imageBarrier(cmd, stack, resolvedColorImages[slot], VK_IMAGE_ASPECT_COLOR_BIT,
                    VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                    VK_PIPELINE_STAGE_TRANSFER_BIT, VK_ACCESS_TRANSFER_WRITE_BIT,
                    VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);
            resolvedColorLayouts[slot] = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
        } else {
            // 1x target: the post pass samples it directly (layout already SHADER_READ_ONLY).
            imageBarrier(cmd, stack, offscreenColorImages[slot], VK_IMAGE_ASPECT_COLOR_BIT,
                    VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                    VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT, VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT,
                    VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT, VK_ACCESS_SHADER_READ_BIT);
        }

        // ---- Pass 3: post-process (tonemap/vignette/FXAA + sRGB encode) onto the swapchain ----
        imageBarrier(cmd, stack, swapchainImages[imageIndex], VK_IMAGE_ASPECT_COLOR_BIT,
                swapchainImageLayouts[imageIndex], VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, 0,
                VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT, VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT);
        swapchainImageLayouts[imageIndex] = VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;

        VkClearValue.Buffer postClear = VkClearValue.calloc(1, stack);
        postClear.get(0).color(c -> c.float32(0, 0.0f).float32(1, 0.0f)
                .float32(2, 0.0f).float32(3, 1.0f)); // fullscreen triangle covers everything
        VkRenderPassBeginInfo postPassInfo = VkRenderPassBeginInfo.calloc(stack)
                .sType(VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO)
                .renderPass(postRenderPass)
                .framebuffer(postFramebuffers[imageIndex])
                .renderArea(r -> r.offset(o -> o.x(0).y(0))
                        .extent(e -> e.width(swapchainW).height(swapchainH)))
                .pClearValues(postClear);
        vkCmdBeginRenderPass(cmd, postPassInfo, VK_SUBPASS_CONTENTS_INLINE);
        setViewportScissor(cmd, stack, 0, 0, swapchainW, swapchainH);
        vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, postPipeline);
        vkCmdBindVertexBuffers(cmd, 0, vb, offsets); // dummy binding, as with the sky pass
        vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, postPipelineLayout, 0,
                stack.longs(postSets[slot]), null);
        vkCmdPushConstants(cmd, postPipelineLayout, VK_SHADER_STAGE_FRAGMENT_BIT, 0, postPush);
        vkCmdDraw(cmd, 3, 1, 0, 0);
        vkCmdEndRenderPass(cmd);
        swapchainImageLayouts[imageIndex] = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR; // finalLayout

        if (doShot) {
            recordScreenshotCopy(cmd, swapchainImages[imageIndex], stack);
        }
        check(vkEndCommandBuffer(cmd), "vkEndCommandBuffer");
    }

    /** Dynamic viewport + scissor covering the given rectangle. */
    private void setViewportScissor(VkCommandBuffer cmd, MemoryStack stack, int x, int y, int w, int h) {
        VkViewport.Buffer viewport = VkViewport.calloc(1, stack)
                .x(x).y(y).width(w).height(h).minDepth(0f).maxDepth(1f);
        vkCmdSetViewport(cmd, 0, viewport);
        VkRect2D.Buffer scissor = VkRect2D.calloc(1, stack);
        scissor.get(0).offset(o -> o.x(x).y(y)).extent(e -> e.width(w).height(h));
        vkCmdSetScissor(cmd, 0, scissor);
    }

    /** Single-image pipeline barrier with explicit layouts and stage/access masks. */
    private void imageBarrier(VkCommandBuffer cmd, MemoryStack stack, long image, int aspectMask,
                              int oldLayout, int newLayout,
                              int srcStage, int srcAccess, int dstStage, int dstAccess) {
        VkImageMemoryBarrier.Buffer b = VkImageMemoryBarrier.calloc(1, stack)
                .sType(VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER)
                .srcAccessMask(srcAccess)
                .dstAccessMask(dstAccess)
                .oldLayout(oldLayout)
                .newLayout(newLayout)
                .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                .dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                .image(image)
                .subresourceRange(s -> s
                        .aspectMask(aspectMask)
                        .baseMipLevel(0)
                        .levelCount(1)
                        .baseArrayLayer(0)
                        .layerCount(1));
        vkCmdPipelineBarrier(cmd, srcStage, dstStage, 0, null, null, b);
    }

    /** sRGB decode for CPU-side constants (offscreen clear color); mirrors the shader's curve. */
    private static float toLinear(float c) {
        c = Math.min(1.0f, Math.max(0.0f, c));
        return c <= 0.04045f ? c / 12.92f : (float) Math.pow((c + 0.055f) / 1.055f, 2.4);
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
        createOffscreenResources(); // recreates extent-dependent targets + post framebuffers/sets
        createCommandPool();
        allocateCommandBuffers();
        log.info("swapchain recreated: {}x{} (msaa {}x)", swapchainW, swapchainH, msaaSamples);
    }

    /**
     * Destroys everything tied to the swapchain extent or its images: offscreen color/depth and
     * resolve targets, main + post framebuffers, swapchain image views. The render passes,
     * shadow maps, descriptor layouts/pools/scene sets and pipelines outlive recreations.
     */
    private void cleanupSwapchain() {
        for (long fb : mainFramebuffers) vkDestroyFramebuffer(device, fb, null);
        mainFramebuffers = new long[0];
        for (long fb : postFramebuffers) vkDestroyFramebuffer(device, fb, null);
        postFramebuffers = new long[0];
        for (int k = 0; k < MAX_FRAMES_IN_FLIGHT; k++) {
            destroyImage(k, offscreenColorImages, offscreenColorMemories, offscreenColorViews);
            destroyImage(k, offscreenDepthImages, offscreenDepthMemories, offscreenDepthViews);
            destroyImage(k, resolvedColorImages, resolvedColorMemories, resolvedColorViews);
        }
        for (long view : imageViews) vkDestroyImageView(device, view, null);
        imageViews = new long[0];
        if (swapchain != NULL) {
            vkDestroySwapchainKHR(device, swapchain, null);
            swapchain = NULL;
        }
    }

    private void destroyImage(int k, long[] images, long[] memories, long[] views) {
        if (views[k] != NULL) {
            vkDestroyImageView(device, views[k], null);
            views[k] = NULL;
        }
        if (images[k] != NULL) {
            vkDestroyImage(device, images[k], null);
            images[k] = NULL;
        }
        if (memories[k] != NULL) {
            vkFreeMemory(device, memories[k], null);
            memories[k] = NULL;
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
            if (dressingVertexBuffer != NULL) vkDestroyBuffer(device, dressingVertexBuffer, null);
            if (dressingVertexMemory != NULL) vkFreeMemory(device, dressingVertexMemory, null);
            if (dressingIndexBuffer != NULL) vkDestroyBuffer(device, dressingIndexBuffer, null);
            if (dressingIndexMemory != NULL) vkFreeMemory(device, dressingIndexMemory, null);
            if (emissiveVertexBuffer != NULL) vkDestroyBuffer(device, emissiveVertexBuffer, null);
            if (emissiveVertexMemory != NULL) vkFreeMemory(device, emissiveVertexMemory, null);
            if (emissiveIndexBuffer != NULL) vkDestroyBuffer(device, emissiveIndexBuffer, null);
            if (emissiveIndexMemory != NULL) vkFreeMemory(device, emissiveIndexMemory, null);
            if (graphicsPipeline != NULL) vkDestroyPipeline(device, graphicsPipeline, null);
            if (hudPipeline != NULL) vkDestroyPipeline(device, hudPipeline, null);
            if (skyPipeline != NULL) vkDestroyPipeline(device, skyPipeline, null);
            if (shadowPipeline != NULL) vkDestroyPipeline(device, shadowPipeline, null);
            if (postPipeline != NULL) vkDestroyPipeline(device, postPipeline, null);
            graphicsPipeline = NULL;
            hudPipeline = NULL;
            skyPipeline = NULL;
            shadowPipeline = NULL;
            postPipeline = NULL;
            if (pipelineLayout != NULL) vkDestroyPipelineLayout(device, pipelineLayout, null);
            if (skyPipelineLayout != NULL) vkDestroyPipelineLayout(device, skyPipelineLayout, null);
            if (shadowPipelineLayout != NULL) vkDestroyPipelineLayout(device, shadowPipelineLayout, null);
            if (postPipelineLayout != NULL) vkDestroyPipelineLayout(device, postPipelineLayout, null);
            skyPipelineLayout = NULL;
            shadowPipelineLayout = NULL;
            postPipelineLayout = NULL;
            // Shadow maps + their render pass/framebuffers/sampler.
            for (int k = 0; k < MAX_FRAMES_IN_FLIGHT; k++) {
                if (shadowFramebuffers[k] != NULL) vkDestroyFramebuffer(device, shadowFramebuffers[k], null);
                destroyImage(k, shadowImages, shadowMemories, shadowViews);
                shadowFramebuffers[k] = NULL;
            }
            if (shadowSampler != NULL) vkDestroySampler(device, shadowSampler, null);
            if (colorSampler != NULL) vkDestroySampler(device, colorSampler, null);
            shadowSampler = NULL;
            colorSampler = NULL;
            if (shadowRenderPass != NULL) vkDestroyRenderPass(device, shadowRenderPass, null);
            shadowRenderPass = NULL;
            // Descriptor infrastructure + UBOs.
            for (int k = 0; k < MAX_FRAMES_IN_FLIGHT; k++) {
                if (uboBuffers[k] != NULL) vkDestroyBuffer(device, uboBuffers[k], null);
                if (uboMemories[k] != NULL) vkFreeMemory(device, uboMemories[k], null);
                uboBuffers[k] = NULL;
                uboMemories[k] = NULL;
            }
            if (sceneDescriptorPool != NULL) vkDestroyDescriptorPool(device, sceneDescriptorPool, null);
            if (postDescriptorPool != NULL) vkDestroyDescriptorPool(device, postDescriptorPool, null);
            sceneDescriptorPool = NULL;
            postDescriptorPool = NULL;
            if (sceneDescriptorSetLayout != NULL) {
                vkDestroyDescriptorSetLayout(device, sceneDescriptorSetLayout, null);
            }
            if (postDescriptorSetLayout != NULL) {
                vkDestroyDescriptorSetLayout(device, postDescriptorSetLayout, null);
            }
            sceneDescriptorSetLayout = NULL;
            postDescriptorSetLayout = NULL;
            if (renderPass != NULL) vkDestroyRenderPass(device, renderPass, null);
            if (postRenderPass != NULL) vkDestroyRenderPass(device, postRenderPass, null);
            postRenderPass = NULL;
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
