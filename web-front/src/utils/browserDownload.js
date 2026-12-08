const { saveDownloadStream } = require('./streamDownload')

function getDownloadMode({ url, panType, headers, requiresDownloader, canSave }) {
  if (String(panType || '').toLowerCase() === 'pcx' || requiresDownloader ||
      Object.values(headers || {}).some(value => typeof value === 'string' && value.trim())) {
    return 'downloader'
  }
  return canSave && /^https?:\/\//i.test(url || '') ? 'stream' : 'native'
}

function chaoxingSharePage(url) {
  return /^https:\/\/pan-yz\.(?:chaoxing\.com|cldisk\.com)\//i.test(url || '') ? url : ''
}

const browserDownload = {
  data() {
    return { streamDownloadTask: null }
  },
  beforeUnmount() {
    this.pauseStreamDownload()
  },
  methods: {
    pauseStreamDownload() {
      this.streamDownloadTask?.controller.abort()
    },
    async startStreamDownload(url, fileInfo = {}) {
      if (this.streamDownloadTask) return
      const suggestedName = String(fileInfo.fileName || 'download').replace(/[\\/:*?"<>|]/g, '_')
      const size = Number(fileInfo.size)
      const total = Number.isSafeInteger(size) && size > 0 ? size : 0
      const controller = new AbortController()
      this.streamDownloadTask = {
        controller,
        saving: false,
        status: '选择新文件，或选择上次暂停的文件继续',
        total,
        percent: 0
      }
      const task = this.streamDownloadTask
      const warnBeforeUnload = (event) => {
        event.preventDefault()
        event.returnValue = ''
      }

      try {
        const handle = await window.showSaveFilePicker({ suggestedName })
        controller.signal.throwIfAborted()
        task.saving = true
        task.status = '正在连接下载地址'
        window.addEventListener('beforeunload', warnBeforeUnload)
        await saveDownloadStream(url, handle, {
          signal: controller.signal,
          total,
          onProgress: (position, existing) => {
            const phase = position <= existing ? '正在校验已保存部分' : '正在保存'
            const processedSize = (position / 1048576).toFixed(1)
            task.percent = total ? Math.floor(position / total * 100) : 0
            task.status = total
              ? `${phase} ${processedSize} / ${(total / 1048576).toFixed(1)} MiB`
              : `${phase} ${processedSize} MiB`
          }
        })
        this.$message.success('文件已保存')
      } catch (error) {
        if (controller.signal.aborted) {
          if (task.saving) this.$message.info('已暂停，下次选择同一文件继续')
        } else if (error.name !== 'AbortError') {
          this.$message.error(error instanceof TypeError && task.saving
            ? '浏览器无法读取这个直链，可试试「直接下载」'
            : (error.message || '流式下载失败'))
        }
      } finally {
        window.removeEventListener('beforeunload', warnBeforeUnload)
        this.streamDownloadTask = null
      }
    }
  }
}

module.exports = { browserDownload, getDownloadMode, chaoxingSharePage }
