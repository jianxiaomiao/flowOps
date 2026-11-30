<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ArrowLeft, ArrowRight, Close, FullScreen } from '@element-plus/icons-vue'
import ticketWorkspaceShot from '@/assets/showcase/ticket-workspace.webp'
import ticketDetailShot from '@/assets/showcase/ticket-detail.webp'
import knowledgeBaseShot from '@/assets/showcase/knowledge-base.webp'
import slaPoliciesShot from '@/assets/showcase/sla-policies.webp'
import rbacGovernanceShot from '@/assets/showcase/rbac-governance.webp'

interface ShowcaseSlide {
  key: string
  title: string
  url: string
  summary: string
  highlights: string[]
  image: string
  alt: string
}

const slides: ShowcaseSlide[] = [
  {
    key: 'tickets',
    title: '多租户工单中心 · 优先级、状态机与站内提醒集中掌控',
    url: 'https://flowops.myxiaomiao.com/tickets',
    summary: '统一收纳内部协同与外部接入工单，按状态、优先级与关键词快速检索，顶部实时同步服务健康态与未读站内通知。',
    highlights: ['P0 / P1 / P2 优先级分级', '实时状态机同步', 'Outbox 站内未读通知'],
    image: ticketWorkspaceShot,
    alt: 'FlowOps 工单协同中心实机界面截图',
  },
  {
    key: 'detail',
    title: '工单详情抽屉 · 7 态受控流转、乐观锁版本与 AI 推荐',
    url: 'https://flowops.myxiaomiao.com/tickets · 工单详情抽屉',
    summary: '清晰追踪每一次分派与状态跃迁时间线，写操作携带版本乐观锁防止并发覆盖，并支持按需触发 AI 相似知识推荐。',
    highlights: ['完整状态流转时间线', '版本号乐观锁防覆盖', '按需触发 AI 知识推荐'],
    image: ticketDetailShot,
    alt: 'FlowOps 工单详情抽屉与状态历史审计实机界面',
  },
  {
    key: 'knowledge',
    title: '结构化知识库沉淀 · 租户与部门级可见范围严格隔离',
    url: 'https://flowops.myxiaomiao.com/knowledge',
    summary: '把反复出现的故障排查步骤沉淀为结构化文档，支持分类治理、草稿/发布/归档全生命周期与租户/部门权限范围控制。',
    highlights: ['分类检索与关键词过滤', '租户 / 部门可见边界', '草稿发布归档闭环'],
    image: knowledgeBaseShot,
    alt: 'FlowOps 团队知识库管理与检索实机界面',
  },
  {
    key: 'sla',
    title: '分级 SLA 服务承诺策略 · 建单即固化时限快照',
    url: 'https://flowops.myxiaomiao.com/sla',
    summary: '按 P0 / P1 / P2 优先级灵活配置首次响应与解决分钟数，新工单自动锁定 SLA 快照，后续调整策略不篡改历史承诺。',
    highlights: ['按优先级定义响应与解决时限', '建单即锁定 SLA 快照', '版本化策略启停控制'],
    image: slaPoliciesShot,
    alt: 'FlowOps SLA 服务承诺策略配置实机界面',
  },
  {
    key: 'rbac',
    title: '细粒度角色权限矩阵与多租户安全边界',
    url: 'https://flowops.myxiaomiao.com/rbac',
    summary: '支持内置管理员与自定义业务角色，统一管理角色授权、用户角色绑定与平台权限字典，保障前后端双重权限守门。',
    highlights: ['内置 + 自定义角色体系', '细粒度权限字典授权', '租户与部门数据范围隔离'],
    image: rbacGovernanceShot,
    alt: 'FlowOps RBAC 角色与权限治理实机界面',
  },
]

const activeIndex = ref(0)
const lightboxOpen = ref(false)
let touchStartX = 0

const currentSlide = computed<ShowcaseSlide>(() => slides[activeIndex.value] ?? slides[0])

function stepSlide(delta: number) {
  activeIndex.value = (activeIndex.value + delta + slides.length) % slides.length
}

function onTouchStart(event: TouchEvent) {
  touchStartX = event.touches[0]?.clientX ?? 0
}

function onTouchEnd(event: TouchEvent) {
  const endX = event.changedTouches[0]?.clientX ?? 0
  const diff = endX - touchStartX
  if (Math.abs(diff) > 42) {
    stepSlide(diff < 0 ? 1 : -1)
  }
}

function handleKeydown(event: KeyboardEvent) {
  if (!lightboxOpen.value) return
  if (event.key === 'Escape') lightboxOpen.value = false
  else if (event.key === 'ArrowLeft') stepSlide(-1)
  else if (event.key === 'ArrowRight') stepSlide(1)
}

onMounted(() => window.addEventListener('keydown', handleKeydown))
onUnmounted(() => window.removeEventListener('keydown', handleKeydown))
</script>

<template>
  <section id="showcase" class="landing-section fo-showcase" aria-label="FlowOps 实机界面演示">
    <div class="fo-showcase__head">
      <div class="landing-section__head">
        <span class="section-kicker">LIVE WORKSPACE SHOWCASE · 实机界面演示</span>
        <h2>真实工作台画面，直观感受轻盈与秩序</h2>
        <p>以下均为 FlowOps 真实运行界面实拍，点击左右箭头切换模块，点击画面即可全屏放大预览。</p>
      </div>
      <div class="fo-showcase__controls" aria-live="polite">
        <span class="fo-showcase__counter">
          {{ String(activeIndex + 1).padStart(2, '0') }} / {{ String(slides.length).padStart(2, '0') }}
        </span>
        <button type="button" class="fo-circle-btn" aria-label="上一张实机演示" @click="stepSlide(-1)">
          <el-icon aria-hidden="true"><ArrowLeft /></el-icon>
        </button>
        <button type="button" class="fo-circle-btn" aria-label="下一张实机演示" @click="stepSlide(1)">
          <el-icon aria-hidden="true"><ArrowRight /></el-icon>
        </button>
      </div>
    </div>

    <div class="fo-browser glass-card">
      <div class="fo-browser__bar">
        <span class="fo-browser__dots" aria-hidden="true"><i /><i /><i /></span>
        <div class="fo-browser__url">
          <span class="fo-live-dot" aria-hidden="true" />
          <code>{{ currentSlide.url }}</code>
        </div>
        <button type="button" class="fo-zoom-btn" @click="lightboxOpen = true">
          <el-icon aria-hidden="true"><FullScreen /></el-icon>
          <span>全屏预览</span>
        </button>
      </div>

      <button
        type="button"
        class="fo-browser__viewport"
        :aria-label="`全屏放大查看：${currentSlide.title}`"
        @click="lightboxOpen = true"
        @touchstart.passive="onTouchStart"
        @touchend.passive="onTouchEnd"
      >
        <Transition name="fo-shot" mode="out-in">
          <img
            :key="currentSlide.key"
            :src="currentSlide.image"
            :alt="currentSlide.alt"
            class="fo-browser__img"
            width="1360"
            height="840"
            decoding="async"
          />
        </Transition>
        <span class="fo-hover-pill">
          <el-icon aria-hidden="true"><FullScreen /></el-icon>
          点击放大查看高清实机界面
        </span>
      </button>

      <div class="fo-browser__caption">
        <div class="fo-browser__copy">
          <h3>{{ currentSlide.title }}</h3>
          <p>{{ currentSlide.summary }}</p>
        </div>
        <ul class="fo-browser__highlights" aria-label="当前界面特性">
          <li v-for="item in currentSlide.highlights" :key="item">{{ item }}</li>
        </ul>
      </div>
    </div>

    <Teleport to="body">
      <div
        v-if="lightboxOpen"
        class="fo-lightbox"
        role="dialog"
        aria-modal="true"
        :aria-label="currentSlide.title"
        @click.self="lightboxOpen = false"
      >
        <div class="fo-lightbox__panel">
          <header class="fo-lightbox__head">
            <div>
              <strong>{{ currentSlide.title }}</strong>
              <code>{{ currentSlide.url }}</code>
            </div>
            <div class="fo-lightbox__tools">
              <button type="button" class="fo-lb-btn" aria-label="上一张" @click="stepSlide(-1)">
                <el-icon aria-hidden="true"><ArrowLeft /></el-icon>
              </button>
              <span class="fo-lb-count">
                {{ String(activeIndex + 1).padStart(2, '0') }} / {{ String(slides.length).padStart(2, '0') }}
              </span>
              <button type="button" class="fo-lb-btn" aria-label="下一张" @click="stepSlide(1)">
                <el-icon aria-hidden="true"><ArrowRight /></el-icon>
              </button>
              <button type="button" class="fo-lb-btn fo-lb-btn--close" aria-label="关闭预览" @click="lightboxOpen = false">
                <el-icon aria-hidden="true"><Close /></el-icon>
              </button>
            </div>
          </header>
          <div class="fo-lightbox__body">
            <img :src="currentSlide.image" :alt="currentSlide.alt" />
          </div>
          <footer class="fo-lightbox__foot">
            <p>{{ currentSlide.summary }}</p>
            <div class="fo-lightbox__chips">
              <span v-for="item in currentSlide.highlights" :key="item">{{ item }}</span>
            </div>
          </footer>
        </div>
      </div>
    </Teleport>
  </section>
</template>

<style scoped>
.fo-showcase {
  display: flex;
  flex-direction: column;
  gap: 20px;
  scroll-margin-top: 96px;
}

.fo-showcase__head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px 20px;
  flex-wrap: wrap;
}

.fo-showcase__controls {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.fo-showcase__counter {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 13px;
  font-weight: 700;
  color: #266048;
  padding: 6px 12px;
  border-radius: 999px;
  background: rgba(74, 152, 114, 0.14);
}

.fo-circle-btn {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  border: 1px solid rgba(35, 65, 53, 0.14);
  background: rgba(255, 255, 255, 0.8);
  color: #1f332c;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: all 0.16s ease;
}

.fo-circle-btn:hover {
  border-color: #3f8f6b;
  color: #2f7556;
}

.fo-browser {
  padding: 0;
  overflow: hidden;
  border-radius: 24px;
}

.fo-browser__bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 12px 18px;
  background: rgba(246, 250, 247, 0.85);
  border-bottom: 1px solid rgba(35, 65, 53, 0.08);
}

.fo-browser__dots {
  display: inline-flex;
  gap: 7px;
  flex-shrink: 0;
}

.fo-browser__dots i {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  display: block;
}

.fo-browser__dots i:nth-child(1) { background: #e88378; }
.fo-browser__dots i:nth-child(2) { background: #e8be68; }
.fo-browser__dots i:nth-child(3) { background: #6ec287; }

.fo-browser__url {
  flex: 1;
  max-width: 520px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 5px 14px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.85);
  border: 1px solid rgba(35, 65, 53, 0.08);
  overflow: hidden;
}

.fo-live-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #3f8f6b;
  flex-shrink: 0;
}

.fo-browser__url code {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
  color: #3b5148;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.fo-zoom-btn {
  border: 1px solid rgba(63, 143, 107, 0.28);
  background: rgba(255, 255, 255, 0.9);
  color: #27644b;
  border-radius: 10px;
  padding: 6px 12px;
  font-size: 12.5px;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  cursor: pointer;
  flex-shrink: 0;
  transition: all 0.16s ease;
}

.fo-zoom-btn:hover {
  background: #3f8f6b;
  border-color: #3f8f6b;
  color: #ffffff;
}

.fo-browser__viewport {
  position: relative;
  display: block;
  width: 100%;
  aspect-ratio: 1360 / 840;
  padding: 0;
  border: 0;
  background: #e5eee9;
  cursor: zoom-in;
  overflow: hidden;
}

.fo-browser__img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: top center;
}

.fo-hover-pill {
  position: absolute;
  right: 18px;
  bottom: 18px;
  padding: 8px 14px;
  border-radius: 999px;
  background: rgba(22, 41, 35, 0.84);
  color: #edf7f2;
  font-size: 12.5px;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  opacity: 0;
  transform: translateY(6px);
  transition: all 0.18s ease;
  backdrop-filter: blur(8px);
}

.fo-browser__viewport:hover .fo-hover-pill,
.fo-browser__viewport:focus-visible .fo-hover-pill {
  opacity: 1;
  transform: translateY(0);
}

.fo-shot-enter-active,
.fo-shot-leave-active {
  transition: opacity 0.2s ease;
}

.fo-shot-enter-from,
.fo-shot-leave-to {
  opacity: 0;
}

.fo-browser__caption {
  padding: 20px 24px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  flex-wrap: wrap;
  background: rgba(255, 255, 255, 0.72);
  border-top: 1px solid rgba(35, 65, 53, 0.08);
}

.fo-browser__copy h3 {
  margin: 0 0 6px;
  font-size: 18px;
  color: #1b2f28;
}

.fo-browser__copy p {
  margin: 0;
  font-size: 14px;
  line-height: 1.6;
  color: #556a62;
  max-width: 640px;
}

.fo-browser__highlights {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.fo-browser__highlights li {
  font-size: 12.5px;
  font-weight: 600;
  padding: 5px 12px;
  border-radius: 999px;
  background: rgba(74, 152, 114, 0.13);
  color: #266048;
}

.fo-lightbox {
  position: fixed;
  inset: 0;
  z-index: 2000;
  background: rgba(16, 30, 26, 0.84);
  backdrop-filter: blur(8px);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
}

.fo-lightbox__panel {
  width: min(1240px, 100%);
  max-height: 92dvh;
  border-radius: 20px;
  overflow: hidden;
  background: #f9fcf9;
  display: flex;
  flex-direction: column;
  box-shadow: 0 32px 80px rgba(0, 0, 0, 0.44);
}

.fo-lightbox__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 14px 18px;
  background: #eef5f0;
  border-bottom: 1px solid rgba(35, 65, 53, 0.1);
}

.fo-lightbox__head strong {
  display: block;
  font-size: 15px;
  color: #1b2f28;
}

.fo-lightbox__head code {
  font-size: 12px;
  color: #4f645c;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}

.fo-lightbox__tools {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.fo-lb-count {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12.5px;
  color: #365047;
  min-width: 44px;
  text-align: center;
}

.fo-lb-btn {
  width: 34px;
  height: 34px;
  border-radius: 10px;
  border: 1px solid rgba(35, 65, 53, 0.16);
  background: #ffffff;
  color: #1b2f28;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.fo-lb-btn:hover {
  border-color: #3f8f6b;
  color: #3f8f6b;
}

.fo-lb-btn--close {
  background: #1b2f28;
  border-color: #1b2f28;
  color: #ffffff;
}

.fo-lb-btn--close:hover {
  background: #3f8f6b;
  border-color: #3f8f6b;
}

.fo-lightbox__body {
  overflow: auto;
  background: #e5eee9;
  display: flex;
  justify-content: center;
}

.fo-lightbox__body img {
  display: block;
  max-width: 100%;
  max-height: 70dvh;
  width: auto;
  height: auto;
  object-fit: contain;
}

.fo-lightbox__foot {
  padding: 14px 18px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
  border-top: 1px solid rgba(35, 65, 53, 0.08);
}

.fo-lightbox__foot p {
  margin: 0;
  font-size: 13.5px;
  color: #4f645c;
}

.fo-lightbox__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.fo-lightbox__chips span {
  font-size: 12px;
  font-weight: 600;
  padding: 4px 10px;
  border-radius: 999px;
  background: rgba(74, 152, 114, 0.14);
  color: #266048;
}

@media (max-width: 960px) {
  .fo-zoom-btn span {
    display: none;
  }
}

@media (max-width: 600px) {
  .fo-browser__bar {
    padding: 10px 12px;
  }

  .fo-browser__caption {
    padding: 16px;
  }
}
</style>
