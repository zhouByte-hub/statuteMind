/**
 * 纯前端增量 MD5（RFC 1321），用于整文件指纹与分片校验值，避免新增依赖。
 * 用法：const m = new Md5(); m.update(bytes); ...; m.hex()
 */
const SHIFTS = [
  7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
  5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20,
  4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
  6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21
]
const K = new Int32Array(64)
for(let i = 0; i < 64; i++) K[i] = (Math.abs(Math.sin(i + 1)) * 4294967296) | 0

/** 处理单个 64 字节分组（就地更新 x 的 a/b/c/d） */
function block(x, p){
  let [a, b, c, d] = x
  for(let i = 0; i < 64; i++){
    let f, g
    if(i < 16){ f = (b & c) | (~b & d); g = i }
    else if(i < 32){ f = (d & b) | (~d & c); g = (5 * i + 1) % 16 }
    else if(i < 48){ f = b ^ c ^ d; g = (3 * i + 5) % 16 }
    else { f = c ^ (b | ~d); g = (7 * i) % 16 }
    const tmp = d
    d = c
    c = b
    const sum = (a + f + K[i] + p[g]) | 0
    b = (b + ((sum << SHIFTS[i]) | (sum >>> (32 - SHIFTS[i])))) | 0
    a = tmp
  }
  x[0] = (x[0] + a) | 0
  x[1] = (x[1] + b) | 0
  x[2] = (x[2] + c) | 0
  x[3] = (x[3] + d) | 0
}

export class Md5 {
  constructor(){
    this.x = [0x67452301, -0x10325477, -0x67452302, 0x10325476] // a b c d 初值
    this.buf = new Uint8Array(64) // 未满一组的残留字节
    this.bufLen = 0
    this.total = 0 // 已累计字节数
  }
  /** 追加字节（可多次调用） */
  update(bytes){
    this.total += bytes.length
    let off = 0
    if(this.bufLen){
      const need = 64 - this.bufLen
      const take = Math.min(need, bytes.length)
      this.buf.set(bytes.subarray(0, take), this.bufLen)
      this.bufLen += take
      off = take
      if(this.bufLen === 64){
        block(this.x, this.bufView())
        this.bufLen = 0
      }
    }
    while(off + 64 <= bytes.length){
      block(this.x, new Int32Array(bytes.buffer, bytes.byteOffset + off, 16))
      off += 64
    }
    if(off < bytes.length){
      this.buf.set(bytes.subarray(off), 0)
      this.bufLen = bytes.length - off
    }
    return this
  }
  bufView(){
    return new Int32Array(this.buf.buffer, 0, 16)
  }
  /** 结束并返回 32 位小写十六进制 */
  hex(){
    // 填充：残留字节 + 0x80 + 若干 0x00 + 64 位小端比特长度，总长为 64 的倍数
    const padLen = ((56 - this.bufLen - 1) % 64 + 64) % 64 + 1
    const tail = new Uint8Array(this.bufLen + padLen + 8)
    tail.set(this.buf.subarray(0, this.bufLen))
    tail[this.bufLen] = 0x80
    const dv = new DataView(tail.buffer)
    dv.setUint32(tail.length - 8, (this.total % 536870912) * 8, true)
    dv.setUint32(tail.length - 4, Math.floor(this.total / 536870912), true)
    for(let off = 0; off < tail.length; off += 64){
      block(this.x, new Int32Array(tail.buffer, off, 16))
    }
    const out = new Uint8Array(16)
    new DataView(out.buffer).setUint32(0, this.x[0] >>> 0, true)
    new DataView(out.buffer).setUint32(4, this.x[1] >>> 0, true)
    new DataView(out.buffer).setUint32(8, this.x[2] >>> 0, true)
    new DataView(out.buffer).setUint32(12, this.x[3] >>> 0, true)
    return [...out].map(b => b.toString(16).padStart(2, '0')).join('')
  }
}

/** 一次性计算字节数组的 MD5 */
export function md5(bytes){
  return new Md5().update(bytes).hex()
}
