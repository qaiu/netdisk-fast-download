const assert = require('node:assert/strict')
const test = require('node:test')
const { normalizeShareUrl, chaoxingLinkKind } = require('./shareInput')

test('extracts an explicit or scheme-less link from Chinese share copy', () => {
  assert.equal(normalizeShareUrl('通过QQ文件闪传分享了【测试】链接：https://qfile.qq.com/q/UJ6dydIBuU。'),
    'https://qfile.qq.com/q/UJ6dydIBuU')
  assert.equal(normalizeShareUrl('发你文件，链接：pan.quark.cn/s/abc123，提取码：1234'),
    'https://pan.quark.cn/s/abc123')
  assert.equal(normalizeShareUrl('lz:abc@1234'), '')
})

test('preserves signed Chaoxing parameters and identifies both share types and the official download', () => {
  const detail = 'https://pan-yz.cldisk.com/v2/external/resourceDetail.html?token=a%2Bb%3Dc&objectId=0123456789abcdef0123456789abcdef&signature=c%2Fd'
  assert.equal(normalizeShareUrl('文件分享：'+detail+'，提取码：abcd'), detail)
  assert.equal(chaoxingLinkKind(detail), 'detail')
  assert.equal(chaoxingLinkKind(normalizeShareUrl('http://pan-yz.chaoxing.com/external/m/file/123')), 'file')
  assert.equal(chaoxingLinkKind(normalizeShareUrl('超星：sharewh.chaoxing.com/share/download/0123456789abcdef0123456789abcdef')), 'download')
  assert.equal(chaoxingLinkKind('https://sharewh.chaoxing.com.example.com/share/download/0123456789abcdef0123456789abcdef'), '')
})
