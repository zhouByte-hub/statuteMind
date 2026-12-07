/**
 * 知识库文档导入 API：对接后端 /import 分片上传链路
 * init → 逐片上传（断点续传，跳过已上传分片）→ merge → task:start 创建导入任务
 */
import { Md5, md5 } from '@/utils/md5'

const BASE = '/api/import'
/** 分片大小 5MB（后端 multipart 单文件上限 50MB，留足余量） */
export const CHUNK_SIZE = 5 * 1024 * 1024
/** 后端 scorpio.import.support 配置的默认扩展名（supportFile 接口失败时兜底） */
const DEFAULT_EXT = ['md', 'markdown', 'docx', 'xlsx', 'xlsm', 'pdf']

/** 统一处理 Result 包装：非 200 抛出后端 message */
async function resJson(resp){
  if(!resp.ok) throw new Error(`服务异常（HTTP ${resp.status}）`)
  const body = await resp.json()
  if(body.code !== 200) throw new Error(body.message || '接口调用失败')
  return body.data
}

/** 支持的文件扩展名（不带点） */
export async function supportExtensions(){
  try{
    const d = await resJson(await fetch(`${BASE}/supportFile`))
    return Array.isArray(d) && d.length ? d : DEFAULT_EXT
  }catch{
    return DEFAULT_EXT
  }
}

/** 分段流式计算整文件 MD5（每 8MB 读一段，避免整文件驻留内存） */
async function hashFile(file, onProgress){
  const hasher = new Md5()
  const SLICE = 8 * 1024 * 1024
  for(let off = 0; off < file.size; off += SLICE){
    hasher.update(new Uint8Array(await file.slice(off, off + SLICE).arrayBuffer()))
    onProgress?.(Math.min(1, (off + SLICE) / file.size))
  }
  return hasher.hex()
}

/**
 * 完整分片上传并创建导入任务
 * hooks: onHash(p) 计算指纹进度；onChunk(done,total) 分片进度；onStage(text) 阶段文案
 * 返回 { taskId, filename, size }
 */
export async function uploadDocument(file, hooks = {}){
  const totalChunk = Math.max(1, Math.ceil(file.size / CHUNK_SIZE))
  const fileMd5 = await hashFile(file, p => hooks.onHash?.(p))

  hooks.onStage?.('初始化上传任务…')
  const init = await resJson(await fetch(`${BASE}/uploadTask:init`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ filename: file.name, fileSize: file.size, totalChunk, chunkSize: CHUNK_SIZE, md5: fileMd5 })
  }))
  const uploadId = init.uploadId
  // 断点续传：后端返回已落盘的分片编号（形如 "0.part"）
  const doneSet = new Set((init.uploadedChunks || []).map(n => parseInt(n, 10)))

  for(let i = 0; i < totalChunk; i++){
    if(doneSet.has(i)){ hooks.onChunk?.(i + 1, totalChunk); continue }
    const blob = file.slice(i * CHUNK_SIZE, Math.min(file.size, (i + 1) * CHUNK_SIZE))
    const fd = new FormData()
    fd.append('uploadId', uploadId)
    fd.append('chunkIndex', String(i))
    fd.append('md5', md5(new Uint8Array(await blob.arrayBuffer())))
    fd.append('file', blob, `${file.name}.part${i}`)
    await resJson(await fetch(`${BASE}/uploadFileChunk`, { method: 'POST', body: fd }))
    hooks.onChunk?.(i + 1, totalChunk)
  }

  hooks.onStage?.('合并分片…')
  const merged = await resJson(await fetch(`${BASE}/uploadFileChunk:merge?uploadId=${encodeURIComponent(uploadId)}`, { method: 'POST' }))

  hooks.onStage?.('创建导入任务…')
  const task = await resJson(await fetch(`${BASE}/task:start`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify([{ key: merged.key, absolutePath: merged.filePath, filename: merged.filename }])
  }))
  return { taskId: task.taskId, filename: merged.filename, size: merged.size }
}

/**
 * 查询导入任务解析状态（异步解析轮询用）
 * 返回 { taskId, taskStatus, failedCount, msg, updateTime }
 * taskStatus: UN_INVOKE 未执行（排队中） / INVOKE 解析中 / END 结束 / ERROR 失败
 */
export async function importTaskStatus(taskId){
  return resJson(await fetch(`${BASE}/task:status?taskId=${encodeURIComponent(taskId)}`))
}

/**
 * 导入任务台账：最近任务列表（按创建时间倒序，含文件与失败明细）
 * 返回 [{ taskId, taskStatus, failedCount, filenames, msg, createTime, updateTime }]
 */
export async function importTaskLogs(limit = 100){
  return resJson(await fetch(`${BASE}/task:list?limit=${limit}`))
}
