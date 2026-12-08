<template>
  <div v-if="task" class="stream-download-status">
    <div class="stream-download-status-row">
      <p role="status">{{ task.status }}</p>
      <el-button v-if="task.saving" size="small" @click="$emit('pause')">暂停</el-button>
    </div>
    <template v-if="task.saving">
      <el-progress
        aria-label="文件下载进度"
        :aria-hidden="task.total ? undefined : 'true'"
        :percentage="task.total ? task.percent : 35"
        :indeterminate="!task.total"
        :show-text="!!task.total" />
      <p class="stream-download-note">下载完成前请不要关闭浏览器或此标签页。需要离开时，先点「暂停」。</p>
    </template>
  </div>
</template>

<script>
export default {
  props: {
    task: { type: Object, default: null }
  },
  emits: ['pause']
}
</script>

<style scoped>
.stream-download-status { margin: 16px 0; }
.stream-download-status-row { display: flex; align-items: center; gap: 8px; margin-bottom: 6px; }
.stream-download-status-row p { margin: 0; }
.stream-download-note { margin: 6px 0 0; font-size: 13px; color: var(--el-text-color-secondary); }
</style>
