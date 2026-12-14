/**
 * 上传前压缩：长边压到 maxSize 以内，按 quality 转 JPEG。
 * 校园网带宽有限，单张 3MB 的原图压到 200KB 左右，上传与首屏都更快。
 * 非图片 / gif 动图直接返回原文件。
 */
export function compressImage(file, { maxSize = 1400, quality = 0.82 } = {}) {
  return new Promise((resolve) => {
    if (!file || !file.type?.startsWith('image/') || file.type === 'image/gif') {
      resolve(file)
      return
    }
    if (file.size <= 400 * 1024) {
      resolve(file)
      return
    }
    const img = new Image()
    const url = URL.createObjectURL(file)
    img.onload = () => {
      URL.revokeObjectURL(url)
      const scale = Math.min(1, maxSize / Math.max(img.width, img.height))
      const w = Math.round(img.width * scale)
      const h = Math.round(img.height * scale)
      const canvas = document.createElement('canvas')
      canvas.width = w
      canvas.height = h
      const ctx = canvas.getContext('2d')
      ctx.fillStyle = '#fff'
      ctx.fillRect(0, 0, w, h)
      ctx.drawImage(img, 0, 0, w, h)
      canvas.toBlob(
        (blob) => {
          if (!blob) {
            resolve(file)
            return
          }
          const name = (file.name || 'image').replace(/\.\w+$/, '') + '.jpg'
          resolve(new File([blob], name, { type: 'image/jpeg', lastModified: Date.now() }))
        },
        'image/jpeg',
        quality
      )
    }
    img.onerror = () => {
      URL.revokeObjectURL(url)
      resolve(file)
    }
    img.src = url
  })
}

/** 上传（自动压缩），返回 /uploads/xxx 地址 */
export async function uploadImage(api, file) {
  const packed = await compressImage(file)
  const res = await api.upload(packed)
  return res.data.url || res.data
}
