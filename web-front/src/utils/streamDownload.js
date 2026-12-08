// Resume without Content-Range by comparing the saved prefix against a new full response.
// Only newly received bytes are written, and the prefix comparison uses one chunk at a time.
async function saveDownloadStream(url, handle, { signal, onProgress, total } = {}) {
  const existing = await handle.getFile()
  const response = await fetch(url, { signal, credentials: 'omit', referrerPolicy: 'no-referrer' })
  const contentType = response.headers.get('content-type') || ''
  if (response.status !== 200 || /^(?:text\/html|application\/(?:problem\+)?json)\b/i.test(contentType) || !response.body) {
    await response.body?.cancel().catch(() => {})
    throw new Error(`未收到可保存的文件（HTTP ${response.status}）`)
  }

  const reader = response.body.getReader()
  let position = 0
  let writer
  let checkpoint = false
  const close = async () => {
    const active = writer
    writer = undefined
    if (active) await active.close()
  }

  try {
    for (;;) {
      const { done, value } = await reader.read()
      signal?.throwIfAborted()
      if (done) break

      if (total && position + value.length > total) {
        checkpoint = false
        throw new Error('收到的数据超过文件大小，未保存本次写入')
      }

      const prefixLength = Math.max(0, Math.min(existing.size - position, value.length))
      if (prefixLength) {
        const previous = new Uint8Array(await existing.slice(position, position + prefixLength).arrayBuffer())
        if (previous.length !== prefixLength || previous.some((byte, i) => byte !== value[i])) {
          throw new Error('所选文件与下载内容不一致，请选择原来的部分文件或另存为新文件')
        }
      }

      if (prefixLength < value.length) {
        checkpoint = false
        if (!writer) {
          writer = await handle.createWritable({ keepExistingData: existing.size > 0 })
          await writer.seek(position + prefixLength)
        }
        await writer.write(value.subarray(prefixLength))
        checkpoint = true
      }

      position += value.length
      onProgress?.(position, existing.size)
    }

    if (position < existing.size || (total && position < total)) {
      throw new Error('下载提前结束，可选择同一文件继续')
    }
    await close()
    return position
  } catch (error) {
    if (checkpoint) await close()
    else await writer?.abort().catch(() => {})
    throw error
  } finally {
    await reader.cancel().catch(() => {})
    reader.releaseLock()
  }
}

module.exports = { saveDownloadStream }
