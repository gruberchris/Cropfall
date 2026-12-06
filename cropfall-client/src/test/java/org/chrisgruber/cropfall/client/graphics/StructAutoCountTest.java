package org.chrisgruber.cropfall.client.graphics;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.KHRSwapchain;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkPresentInfoKHR;
import org.lwjgl.vulkan.VkSubmitInfo;

/**
 * Regression test for an LWJGL 3.4.3 codegen quirk: {@code VkSubmitInfo.pWaitSemaphores}
 * does NOT auto-set {@code waitSemaphoreCount} (stays 0), which made every submit a
 * no-wait no-op → black screen with zero return-code errors (only validation layers
 * flagged it: MissingAcquireWait + semaphore-01286). Production code therefore sets
 * submit/present counts explicitly; this test pins that pattern.
 */
class StructAutoCountTest {
    @Test
    void explicitSubmitCountsStick() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkSubmitInfo s = VkSubmitInfo.calloc(stack).sType(VK10.VK_STRUCTURE_TYPE_SUBMIT_INFO)
                    .pWaitSemaphores(stack.longs(1L))
                    .waitSemaphoreCount(1)
                    .pWaitDstStageMask(stack.ints(2))
                    .pCommandBuffers(stack.mallocPointer(1))
                    .pSignalSemaphores(stack.longs(3L));
            assertEquals(1, s.waitSemaphoreCount(), "submit must wait on 1 semaphore");
            assertEquals(1, s.commandBufferCount(), "submit must include 1 command buffer");
            assertEquals(1, s.signalSemaphoreCount(), "submit must signal 1 semaphore");

            VkPresentInfoKHR p = VkPresentInfoKHR.calloc(stack)
                    .sType(KHRSwapchain.VK_STRUCTURE_TYPE_PRESENT_INFO_KHR)
                    .pWaitSemaphores(stack.longs(1L))
                    .swapchainCount(1)
                    .pSwapchains(stack.longs(2L))
                    .pImageIndices(stack.ints(0));
            assertEquals(1, p.waitSemaphoreCount(), "present must wait on 1 semaphore");
            assertEquals(1, p.swapchainCount(), "present must present 1 swapchain");
        }
    }

    @Test
    void clearValueWritesStick() {
        // If ClearColor writes didn't stick, every frame would clear to black with
        // zero validation errors. Pin the write-through behavior production relies on.
        try (MemoryStack stack = MemoryStack.stackPush()) {
            org.lwjgl.vulkan.VkClearValue.Buffer clear =
                    org.lwjgl.vulkan.VkClearValue.calloc(2, stack);
            clear.get(0).color(c -> c.float32(0, 1.0f).float32(1, 0.5f).float32(2, 0.25f).float32(3, 1.0f));
            clear.get(1).depthStencil(d -> d.depth(0.5f).stencil(7));
            assertEquals(1.0f, clear.get(0).color().float32(0), 1e-6f, "clear R must stick");
            assertEquals(0.5f, clear.get(0).color().float32(1), 1e-6f, "clear G must stick");
            assertEquals(0.5f, clear.get(1).depthStencil().depth(), 1e-6f, "clear depth must stick");
            assertEquals(7, clear.get(1).depthStencil().stencil(), "clear stencil must stick");
        }
    }

    @Test
    void renderAreaConsumerWritesThrough() {
        // The render pass begin is the only call using doubly-nested consumers. An empty
        // render area is VALID (no validation error) and renders nothing — silent black.
        try (MemoryStack stack = MemoryStack.stackPush()) {
            org.lwjgl.vulkan.VkRenderPassBeginInfo passInfo =
                    org.lwjgl.vulkan.VkRenderPassBeginInfo.calloc(stack)
                            .sType(VK10.VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO)
                            .renderArea(r -> r.offset(o -> o.x(0).y(0))
                                    .extent(e -> e.width(1280).height(674)));
            assertEquals(0, passInfo.renderArea().offset().x(), "area x must stick");
            assertEquals(0, passInfo.renderArea().offset().y(), "area y must stick");
            assertEquals(1280, passInfo.renderArea().extent().width(), "area w must stick");
            assertEquals(674, passInfo.renderArea().extent().height(), "area h must stick");
        }
    }

    @Test
    void nativeByteLayoutMatchesSpec() {
        // Breaks accessor circularity: read raw native bytes at SPEC offsets and compare
        // with what the accessors report. A mismatch means broken codegen (writes land
        // where native code doesn't look) — silent black screen with zero validation errors.
        try (MemoryStack stack = MemoryStack.stackPush()) {
            // VkAttachmentDescription: flags:0 format:4 samples:8 loadOp:12 storeOp:16
            //   stencilLoad:20 stencilStore:24 initial:28 final:32  (36 bytes)
            org.lwjgl.vulkan.VkAttachmentDescription.Buffer attachments =
                    org.lwjgl.vulkan.VkAttachmentDescription.calloc(2, stack);
            attachments.get(0)
                    .format(VK10.VK_FORMAT_B8G8R8A8_SRGB)
                    .samples(VK10.VK_SAMPLE_COUNT_1_BIT)
                    .loadOp(VK10.VK_ATTACHMENT_LOAD_OP_CLEAR)
                    .storeOp(VK10.VK_ATTACHMENT_STORE_OP_STORE)
                    .stencilLoadOp(VK10.VK_ATTACHMENT_LOAD_OP_DONT_CARE)
                    .stencilStoreOp(VK10.VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .initialLayout(VK10.VK_IMAGE_LAYOUT_UNDEFINED)
                    .finalLayout(1000001004); // PRESENT_SRC_KHR
            long base0 = attachments.address();
            assertEquals(VK10.VK_FORMAT_B8G8R8A8_SRGB,
                    org.lwjgl.system.MemoryUtil.memGetInt(base0 + 4), "format @4");
            assertEquals(VK10.VK_ATTACHMENT_LOAD_OP_CLEAR,
                    org.lwjgl.system.MemoryUtil.memGetInt(base0 + 12), "loadOp @12");
            assertEquals(VK10.VK_ATTACHMENT_STORE_OP_STORE,
                    org.lwjgl.system.MemoryUtil.memGetInt(base0 + 16), "storeOp @16");
            // Second element stride must equal SIZEOF.
            long base1 = attachments.address() + org.lwjgl.vulkan.VkAttachmentDescription.SIZEOF;
            assertEquals(0, org.lwjgl.system.MemoryUtil.memGetInt(base1 + 12),
                    "second desc loadOp @SIZEOF+12 must be zero (calloc)");
            System.out.println("SIZEOF VkAttachmentDescription="
                    + org.lwjgl.vulkan.VkAttachmentDescription.SIZEOF);

            // VkRenderPassBeginInfo: sType:0 pNext:8 renderPass:16 framebuffer:24
            //   renderArea:32(offset 32{x,y} extent 40{w,h}) clearValueCount:48 pClearValues:56
            long fakePass = 0x12345678L;
            long fakeFb = 0x87654321L;
            org.lwjgl.vulkan.VkRenderPassBeginInfo passInfo =
                    org.lwjgl.vulkan.VkRenderPassBeginInfo.calloc(stack)
                            .sType(VK10.VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO)
                            .renderPass(fakePass)
                            .framebuffer(fakeFb)
                            .renderArea(r -> r.offset(o -> o.x(0).y(0))
                                    .extent(e -> e.width(1280).height(674)))
                            .pClearValues(org.lwjgl.vulkan.VkClearValue.calloc(2, stack));
            long pb = passInfo.address();
            assertEquals(fakePass, org.lwjgl.system.MemoryUtil.memGetLong(pb + 16), "renderPass @16");
            assertEquals(fakeFb, org.lwjgl.system.MemoryUtil.memGetLong(pb + 24), "framebuffer @24");
            assertEquals(1280, org.lwjgl.system.MemoryUtil.memGetInt(pb + 40), "area.w @40");
            assertEquals(674, org.lwjgl.system.MemoryUtil.memGetInt(pb + 44), "area.h @44");
            assertEquals(2, org.lwjgl.system.MemoryUtil.memGetInt(pb + 48), "clearCount @48");
            assertEquals(0L, org.lwjgl.system.MemoryUtil.memGetLong(pb + 8), "pNext @8 must be NULL");
        }
    }

    @Test
    void writeDescriptorSetCountMustBeExplicit() {
        // VkWriteDescriptorSet.descriptorCount is NOT auto-derived from pBufferInfo/pImageInfo
        // in LWJGL 3.4.3 — it stays 0, making every vkUpdateDescriptorSets a silent no-op. The
        // result is descriptor sets that read as zeros: fully black scene/post output with zero
        // return-code errors (the A1 black-screen bug). Production sets the count explicitly on
        // every write; this test pins both the quirk and the explicit-count pattern.
        try (MemoryStack stack = MemoryStack.stackPush()) {
            org.lwjgl.vulkan.VkDescriptorBufferInfo.Buffer bufInfo =
                    org.lwjgl.vulkan.VkDescriptorBufferInfo.calloc(1, stack)
                            .buffer(0x1234L).offset(0).range(96);
            org.lwjgl.vulkan.VkWriteDescriptorSet.Buffer w =
                    org.lwjgl.vulkan.VkWriteDescriptorSet.calloc(1, stack)
                            .sType(VK10.VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
                            .dstSet(0xABCL).dstBinding(0)
                            .descriptorType(VK10.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER)
                            .pBufferInfo(bufInfo);
            assertEquals(0, w.get(0).descriptorCount(),
                    "quirk gone? descriptorCount may now auto-derive — revisit the workaround");

            // The production pattern: explicit count survives alongside the pointer info.
            w.get(0).descriptorCount(1);
            assertEquals(1, w.get(0).descriptorCount(), "explicit descriptorCount must stick");
            assertEquals(0x1234L, w.get(0).pBufferInfo().buffer(), "buffer info must survive");

            org.lwjgl.vulkan.VkDescriptorImageInfo.Buffer imgInfo =
                    org.lwjgl.vulkan.VkDescriptorImageInfo.calloc(1, stack)
                            .sampler(0x1L).imageView(0x2L)
                            .imageLayout(VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
            org.lwjgl.vulkan.VkWriteDescriptorSet.Buffer w2 =
                    org.lwjgl.vulkan.VkWriteDescriptorSet.calloc(1, stack)
                            .sType(VK10.VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
                            .dstSet(0xABCL).dstBinding(1)
                            .descriptorType(VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                            .descriptorCount(1)
                            .pImageInfo(imgInfo);
            assertEquals(1, w2.get(0).descriptorCount(), "CIS write count must stick");
        }
    }

    @Test
    void documentsAutoCountQuirk() {
        // Documents WHY the explicit counts above exist. If a future LWJGL fixes the
        // codegen, this test starts failing — that is the signal to drop the workaround.
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkSubmitInfo s = VkSubmitInfo.calloc(stack).sType(VK10.VK_STRUCTURE_TYPE_SUBMIT_INFO)
                    .pWaitSemaphores(stack.longs(1L));
            assertEquals(0, s.waitSemaphoreCount(),
                    "quirk gone? remove explicit waitSemaphoreCount workaround");

            org.lwjgl.vulkan.VkAttachmentReference.Buffer colorRef =
                    org.lwjgl.vulkan.VkAttachmentReference.calloc(1, stack)
                            .attachment(0)
                            .layout(VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
            org.lwjgl.vulkan.VkSubpassDescription subpass =
                    org.lwjgl.vulkan.VkSubpassDescription.calloc(stack)
                            .pipelineBindPoint(VK10.VK_PIPELINE_BIND_POINT_GRAPHICS)
                            .pColorAttachments(colorRef);
            assertEquals(0, subpass.colorAttachmentCount(),
                    "pColorAttachments does not auto-set colorAttachmentCount in LWJGL 3.4.3");
            subpass.colorAttachmentCount(1);
            assertEquals(1, subpass.colorAttachmentCount());
        }
    }
}
