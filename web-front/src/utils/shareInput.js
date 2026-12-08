const shareUrlPattern = /https?:\/\/[^\s<>"'`，。；！？，：、）】》\u3400-\u9fff]+|(?<![\w./@:-])(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\.)+[a-z]{2,}(?::\d+)?\/[^\s<>"'`，。；！？，：、）】》\u3400-\u9fff]+/gi

function extractShareUrl(input) {
  const text = String(input || '').replace(/\u200B/g, '').trim()
  for (const match of text.matchAll(shareUrlPattern)) {
    // Preserve percent escapes and all query parameters. The share signature may cover them.
    const candidate = match[0].replace(/[.,;!?)\]}]+$/, '')
    const url = /^https?:\/\//i.test(candidate) ? candidate : 'https://' + candidate
    try {
      const parsed = new URL(url)
      if (parsed.username || parsed.password) continue
      return url.replace(/^https?:/i, scheme => scheme.toLowerCase())
    } catch (_) {
      // Continue looking for a valid link in the share text.
    }
  }
  return ''
}

function chaoxingLinkKind(url) {
  if (/^https?:\/\/sharewh\.chaoxing\.com\/share\/download\/[a-f\d]{32}\/?(?:[?#]|$)/i.test(url || '')) {
    return 'download'
  }
  if (/^https?:\/\/pan-yz\.(?:chaoxing\.com|cldisk\.com)\/v2\/external\/resourceDetail\.html(?:[?#]|$)/i.test(url || '')) {
    return 'detail'
  }
  if (/^https?:\/\/pan-yz\.(?:chaoxing\.com|cldisk\.com)\/external\/m\/file\/\w+(?:[/?#]|$)/i.test(url || '')) {
    return 'file'
  }
  return ''
}

function normalizeShareUrl(input) {
  const url = extractShareUrl(input)
  return chaoxingLinkKind(url) ? url.replace(/^http:/i, 'https:') : url
}

module.exports = { normalizeShareUrl, chaoxingLinkKind }
