<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { query,send,useCommand,useResource } from '../api/academy'
import { request } from '../api/http'
import { audiences } from '../api/advisor'
import { localMinute } from '../api/registration'
import LoadError from './LoadError.vue'
import { useDialogDraft } from '../composables/unsaved'

interface Publication {
  id:number;revision:number;version:number;activeVersion:number;title:string;enabled:number;audience:string
  origin:string;keywords:string;author:string;created:string;pieces:number
}
interface Piece {locator:string;content:string}
const path='assistant/documents'
const {data,loading,error,refresh}=useResource(()=>query<Publication[]>(path))
const {busy,run}=useCommand(refresh)
const {run:read,busy:reading}=useCommand()
const upload=ref(false)
const original=ref<Publication>()
const versionOf=ref<Publication>()
const parts=ref<Piece[]>([])
const viewing=ref<Piece[]>([])
const selected=ref<File>()
const form=reactive({title:'',origin:'',audience:'all',keywords:''})
const cancel=useDialogDraft(upload,()=>({...form,file:selected.value?.name}),busy)
const keyword=ref('')
const entries=computed(()=>data.value?.filter(item=>item.title.includes(keyword.value.trim()))||[])
function start(item?:Publication){
  original.value=item
  selected.value=undefined
  parts.value=[]
  Object.assign(form,{title:item?.title||'',origin:item?.origin||'',audience:item?.audience||'all',keywords:item?.keywords||''})
  upload.value=true
}
function choose(e:Event){
  const field=e.target as HTMLInputElement
  const file=field.files?.[0]
  field.value=''
  parts.value=[]
  selected.value=undefined
  if(!file)return
  if(!/\.(pdf|docx)$/i.test(file.name) || file.size>5*1024*1024)return ElMessage.warning('请选择不大于 5 MB 的 PDF 或 DOCX')
  selected.value=file
  const body=new FormData()
  body.append('file',file)
  void read(async()=>{
    const result=await request<Piece[]>('/api/academic/'+path+'/preview',{method:'POST',body})
    if(selected.value===file)parts.value=result
  })
}
async function publish(){
  if(!selected.value || !parts.value.length)return
  const body=new FormData()
  body.append('file',selected.value)
  for(const [key,val] of Object.entries(form))body.append(key,val)
  body.append('document',String(original.value?.id||0))
  body.append('revision',String(original.value?.revision||0))
  if(await run(()=>request('/api/academic/'+path,{method:'POST',body}),'确认来源和可见身份无误？仅新版本参与搜索，旧版本可恢复。')){
    upload.value=false;selected.value=undefined;parts.value=[]
  }
}
function activate(item:Publication,enabled:boolean){
  void run(()=>send(path+'/activate',{document:item.id,revision:item.revision,version:item.version,enabled}),
    enabled?'启用此版本并恢复该版本的可见范围？':'停用后该文档将不参与搜索，确认继续？')
}
function show(item:Publication){
  void read(async()=>{
    viewing.value=await query<Piece[]>(path+'/'+item.id+'/'+item.version)
    versionOf.value=item
  })
}
</script>
<template>
  <div class="ac-stack" v-loading="loading">
    <p class="ac-note">上传获准公开的制度原文。仅保存提取的文字、来源和版本，扫描件需先识别文字。</p>
    <div class="ac-row"><el-input v-model="keyword" clearable placeholder="按标题查找"/><el-button type="primary" @click="start()">导入制度</el-button></div>
    <LoadError :message="error" @retry="refresh"/>
    <article class="ac-tile" v-for="item in entries" :key="item.id+'-'+item.version">
      <div class="ac-split"><h3>{{ item.title }} · 第 {{ item.version }} 版</h3>
        <el-tag :type="item.enabled && item.version===item.activeVersion?'success':'info'">{{ item.version!==item.activeVersion?'历史':item.enabled?'已启用':'已停用' }}</el-tag>
      </div>
      <p class="ac-note">{{ item.origin }} · {{ audiences[item.audience] }} · {{ item.pieces }} 个片段</p>
      <p class="ac-note">{{ item.author }} · {{ localMinute(item.created) }}</p>
      <div class="ac-row">
        <el-button :disabled="reading" @click="show(item)">查看原文</el-button>
        <el-button v-if="item.version===item.activeVersion" @click="start(item)">上传新版</el-button>
        <el-button :disabled="busy" @click="activate(item,item.version!==item.activeVersion || !item.enabled)">
          {{ item.version!==item.activeVersion?'恢复此版':item.enabled?'停用':'启用' }}
        </el-button>
      </div>
    </article>
    <el-empty v-if="!loading && !entries.length" description="暂无匹配的制度文档"/>
    <el-dialog v-model="upload" title="导入制度文档" width="min(96vw,660px)" append-to-body destroy-on-close :before-close="cancel">
      <el-form label-position="top" class="ac-stack" :disabled="busy">
        <el-form-item label="文件（PDF 或 DOCX，最多 5 MB）">
          <input type="file" accept=".pdf,.docx" @change="choose" style="max-width:100%" :disabled="reading">
          <span v-if="selected">{{ selected.name }}</span>
        </el-form-item>
        <el-form-item label="制度标题"><el-input v-model="form.title" :disabled="!!original" maxlength="100"/></el-form-item>
        <el-form-item label="来源"><el-input v-model="form.origin" maxlength="120" placeholder="发布单位、文件编号"/></el-form-item>
        <el-form-item label="检索词"><el-input v-model="form.keywords" maxlength="160" placeholder="多个词用空格分隔"/></el-form-item>
        <el-form-item label="可见范围"><el-select v-model="form.audience"><el-option v-for="(v,k) in audiences" :key="k" :label="v" :value="k"/></el-select></el-form-item>
        <section v-loading="reading" v-if="parts.length || reading"><b>文字预览（{{ parts.length }}）</b>
          <div class="pieces"><div v-for="p in parts" :key="p.locator"><strong>{{ p.locator }}</strong><p>{{ p.content }}</p></div></div>
        </section>
      </el-form>
      <template #footer><el-button @click="cancel()">取消</el-button><el-button type="primary" :loading="busy" :disabled="reading||!parts.length" @click="publish">确认发布</el-button></template>
    </el-dialog>
    <el-dialog v-if="versionOf" :model-value="true" :title="versionOf.title" width="min(96vw,720px)" append-to-body @close="versionOf=undefined">
      <div class="pieces"><div v-for="p in viewing" :key="p.locator"><strong>{{ p.locator }}</strong><p>{{ p.content }}</p></div></div>
    </el-dialog>
  </div>
</template>
<style scoped>
.pieces{max-height:42vh;overflow:auto;white-space:pre-wrap;overflow-wrap:anywhere;line-height:1.8;padding:12px;background:var(--surface-subtle)}
</style>
