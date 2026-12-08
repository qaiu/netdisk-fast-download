const assert = require('node:assert/strict')
const test = require('node:test')
const { saveDownloadStream } = require('./streamDownload.js')
const { getDownloadMode, chaoxingSharePage } = require('./browserDownload.js')

function localFile(initial) {
  let saved = initial
  return {
    contents: () => saved,
    getFile: async () => new Blob([saved]),
    createWritable: async ({ keepExistingData }) => {
      let pending = keepExistingData ? saved : ''
      let offset = 0
      return {
        seek: async value => { offset = value },
        write: async (chunk) => {
          const text = new TextDecoder().decode(chunk)
          pending = pending.slice(0, offset) + text + pending.slice(offset + text.length)
          offset += text.length
        },
        close: async () => { saved = pending },
        abort: async () => {}
      }
    }
  }
}

test('saves a checkpoint after interruption and resumes without a Range header', async (t) => {
  const file = localFile('ab')
  const encoder = new TextEncoder()
  let pulls = 0
  t.mock.method(globalThis, 'fetch', async () => new Response(new ReadableStream({
    pull(controller) {
      if (pulls++ === 0) controller.enqueue(encoder.encode('abc'))
      else controller.error(new Error('connection lost'))
    }
  }, { highWaterMark: 0 })))
  await assert.rejects(saveDownloadStream('https://example.test/file', file), /connection lost/)
  assert.equal(file.contents(), 'abc')

  t.mock.restoreAll()
  t.mock.method(globalThis, 'fetch', async (_url, options) => {
    assert.equal(new Headers(options.headers).has('range'), false)
    return new Response(encoder.encode('abcdef'))
  })
  assert.equal(await saveDownloadStream('https://example.test/file', file, { total: 6 }), 6)
  assert.equal(file.contents(), 'abcdef')
})

test('never appends a different file or an HTML error page', async (t) => {
  const file = localFile('abc')
  t.mock.method(globalThis, 'fetch', async () => new Response('abd'))
  await assert.rejects(saveDownloadStream('https://example.test/file', file), /不一致/)
  assert.equal(file.contents(), 'abc')

  t.mock.restoreAll()
  t.mock.method(globalThis, 'fetch', async () => new Response('<html>error</html>', {
    headers: { 'Content-Type': 'text/html' }
  }))
  await assert.rejects(saveDownloadStream('https://example.test/file', file), /未收到可保存的文件/)
  assert.equal(file.contents(), 'abc')
})

test('prefers browser streaming only when the link can be opened without special headers', () => {
  const plain = { url: 'https://example.test/file', canSave: true }
  assert.equal(getDownloadMode(plain), 'stream')
  assert.equal(getDownloadMode({ ...plain, canSave: false }), 'native')
  assert.equal(getDownloadMode({ ...plain, url: 'blob:test' }), 'native')
  assert.equal(getDownloadMode({ ...plain, panType: 'pcx' }), 'downloader')
  assert.equal(getDownloadMode({ ...plain, headers: { Referer: 'https://example.test/' } }), 'downloader')
  assert.equal(getDownloadMode({ ...plain, requiresDownloader: true }), 'downloader')
  assert.equal(chaoxingSharePage('https://pan-yz.cldisk.com.example.test/external/m/file/123'), '')
})
