<script setup lang="ts">
import { computed, ref,defineAsyncComponent } from 'vue'
import { ElMessage } from 'element-plus'
import { can } from '../../session'
import { IconArrowRight, IconBook2, IconSparkles } from '../../icons'
import { query,send,useCommand,useResource } from '../../api/academy'
import { type Answer,type Article,audiences,starter,labels } from '../../api/advisor'
import { useDialogDraft } from '../../composables/unsaved'
import { report } from '../../composables/list'
import AcademicPage from '../../components/AcademicPage.vue'
import EmptyState from '../../components/EmptyState.vue'
import LoadError from '../../components/LoadError.vue'

const PolicyDocuments=defineAsyncComponent(()=>import('../../components/PolicyDocuments.vue'))
const files=ref(false)
const roles=[{name:'管理员',key:'admin'},{name:'教师',key:'teacher'},{name:'学生',key:'student'}].filter(r=>can(r.name))
const role=ref(roles[0]?.key || 'student')
const suggestions=computed(()=>starter[role.value] || [])
const question=ref('')
const loading=ref(false)
const history=ref<{text:string;answer:Answer}[]>([])
const latest=computed(()=>history.value[0])
const panel=ref(false)
const form=ref(false)
const {data,loading:reading,error,refresh}=useResource(()=>query<Article[]>('assistant/policies'),false)
const {busy,run}=useCommand(refresh)
const blank=()=>({title:'',body:'',keywords:'',source:'',audience:'all'})
const guide=ref(blank())
const cancel=useDialogDraft(form,()=>guide.value,busy)
function clear() {history.value=[]; question.value=''}
function openGuide() {panel.value=true; void refresh()}
function writeGuide() {guide.value=blank();form.value=true}
function publish() {
  if (!guide.value.title.trim() || !guide.value.body.trim() || !guide.value.source.trim() || !guide.value.keywords.trim())
    return ElMessage.warning('请完整填写知识条目及来源')
  void run(()=>send('assistant/policies',guide.value),'保存后将在指定角色的检索结果中可见，请确认内容和来源。',()=>{form.value=false})
}
function toggle(item:Article) {
  void run(()=>send('assistant/policies/switch',{id:item.id,enabled:!item.enabled}),item.enabled?'确认停用这条内容？':'重新启用这条内容？')
}
async function ask(input:string) {
  const text=input.trim()
  if (!text || loading.value) return
  loading.value=true
  try {
    const answer=await send<Answer>('assistant',{role:role.value,question:text})
    history.value=[{text,answer},...history.value].slice(0,8)
    question.value=''
  } catch(e) { report(e) }
  finally { loading.value=false }
}
</script>
<template>
  <AcademicPage title="教务助手" hint="查询本人的教务安排和办事依据。助手只能读取信息，办理业务需要在对应页面确认。"
    :hide-refresh="!latest" :loading="false" error="" @refresh="latest && !loading && ask(latest.text)">
    <template #tools>
      <el-radio-group v-if="roles.length>1" :disabled="loading" v-model="role" @change="clear">
        <el-radio-button v-for="r in roles" :key="r.key" :value="r.key">{{ r.name }}</el-radio-button>
      </el-radio-group>
      <el-button v-if="can('管理员')" @click="files=true">制度文档</el-button>
      <el-button v-if="can('管理员')" :icon="IconBook2" @click="openGuide">知识库管理</el-button>
    </template>
    <div class="advisor-layout">
      <div class="ac-stack">
        <el-card shadow="never" class="question-panel">
          <div class="ac-stack">
            <div class="advisor-greeting"><IconSparkles :size="24" /><h2>今天想了解什么？</h2></div>
            <form class="ac-stack" @submit.prevent="ask(question)">
              <el-input v-model="question" type="textarea" :autosize="{minRows:3,maxRows:6}" :maxlength="250" show-word-limit
                aria-label="教务问题" :placeholder="'例如，'+suggestions[0]" :disabled="loading" @keydown.ctrl.enter.prevent="ask(question)" />
              <div class="ac-split">
                <span class="ac-note">请勿填写密码、证件号码或他人的个人资料。</span>
                <el-button type="primary" native-type="submit" :loading="loading" :disabled="!question.trim()">提问 <IconArrowRight :size="17" /></el-button>
              </div>
            </form>
          </div>
        </el-card>
        <section v-if="loading" class="ac-tile" aria-live="polite">
          <b>正在核对可读的教务信息…</b><el-skeleton animated :rows="3" />
        </section>
        <article v-else-if="latest" class="ac-tile answer" aria-live="polite">
          <div class="ac-split"><span class="ac-note">{{ latest.text }}</span>
            <el-tag :type="latest.answer.mode==='LIVE'?'success':'info'">{{ labels[latest.answer.mode] }}</el-tag></div>
          <h2>{{ latest.answer.title }}</h2><p>{{ latest.answer.message }}</p>
          <ul v-if="latest.answer.lines.length" class="ac-list"><li v-for="(line,i) in latest.answer.lines" :key="i">{{ line }}</li></ul>
          <router-link v-if="latest.answer.path" :to="latest.answer.title==='申请草稿' && latest.answer.lines[0] ? {path:'/home/workflows',query:{kind:latest.answer.path.split('=')[1]},state:{guideDraft:latest.answer.lines[0]}} : latest.answer.path" class="jump">前往办理或查看详情 <IconArrowRight :size="17" /></router-link>
          <p v-if="latest.answer.mode==='LOCAL_MODEL'" class="ac-note">本地模型精简了办事说明，请以来源原文为准。</p>
          <details v-for="(source,i) in latest.answer.sources" :key="i">
            <summary>依据 {{ i+1 }}　{{ source.title }} · {{ source.origin }}</summary>
            <p v-if="source.excerpt">{{ source.excerpt }}</p>
            <router-link v-if="source.path" :to="source.path">打开相关页面</router-link>
          </details>
        </article>
        <article v-else class="ac-tile ac-primary">
          <h2>可查范围</h2>
          <p>{{role==='admin'?'扩班需求、排课规则和教务待办':role==='teacher'?'本人教学班成绩分析、个人授课与监考、录分和更正流程':'个人课表、绩点试算、替代课程、选课方案和申请草稿'}}</p>
          <p class="ac-note">办事指南会附检索来源。个人数据按登录身份实时查询，不写入浏览器持久存储。</p>
        </article>
      </div>
      <aside class="ac-stack">
        <section class="ac-tile"><h2>常见问题</h2>
          <button v-for="q in suggestions" :key="q" :disabled="loading" class="prompt" @click="ask(q)">
            {{ q }} <IconArrowRight :size="16" /></button>
        </section>
        <section class="ac-tile" v-if="history.length">
          <div class="ac-split"><h2>最近提问</h2><el-button link type="primary" :disabled="loading" @click="clear">清空</el-button></div>
          <button v-for="(item,i) in history" :key="i" :disabled="loading" class="prompt" @click="ask(item.text)">{{ item.text }}</button>
        </section>
      </aside>
    </div>
    <el-drawer v-if="can('管理员')" v-model="files" title="制度文件与版本" size="min(95vw,720px)" class="ac-panel" destroy-on-close>
      <PolicyDocuments v-if="files" />
    </el-drawer>
    <el-drawer v-if="can('管理员')" v-model="panel" size="min(680px,100%)" title="校内办事知识库" class="ac-panel">
      <div class="ac-stack" v-loading="reading">
        <div class="ac-split"><p class="ac-note">按角色检索。修订时请先停用旧条目，再发布新版。</p>
          <el-button type="primary" @click="writeGuide">发布条目</el-button></div>
        <LoadError :message="error" @retry="refresh" />
        <EmptyState v-if="!error && !reading && !data?.length" description="目前使用系统操作手册，可补充审核过的校内制度。" />
        <article class="ac-tile" v-for="a in data" :key="a.id">
          <div class="ac-split"><h2>{{ a.title }}</h2>
            <el-tag :type="a.enabled?'success':'info'">{{ a.enabled?'已启用':'已停用' }}</el-tag></div>
          <p class="ac-note">{{ a.source }} · {{ audiences[a.audience] }}</p><p>{{ a.body }}</p>
          <el-button :disabled="busy" @click="toggle(a)">{{ a.enabled?'停用':'启用' }}</el-button>
        </article>
      </div>
      <el-dialog v-model="form" append-to-body title="发布知识条目" width="min(560px,95%)" :before-close="cancel">
        <el-form label-position="top" :disabled="busy" @submit.prevent>
          <el-form-item label="标题"><el-input v-model="guide.title" maxlength="100" /></el-form-item>
          <el-form-item label="检索词或常见问法"><el-input v-model="guide.keywords" maxlength="160" /></el-form-item>
          <el-form-item label="制度文件与版本来源"><el-input v-model="guide.source" maxlength="120" /></el-form-item>
          <el-form-item label="可见范围"><el-select v-model="guide.audience">
            <el-option v-for="(title,key) in audiences" :key="key" :value="key" :label="title" /></el-select></el-form-item>
          <el-form-item label="内容"><el-input type="textarea" :rows="6" show-word-limit maxlength="2000" v-model="guide.body" /></el-form-item>
        </el-form>
        <template #footer><el-button @click="cancel">取消</el-button><el-button type="primary" :loading="busy" @click="publish">发布</el-button></template>
      </el-dialog>
    </el-drawer>
  </AcademicPage>
</template>
<style scoped>
.advisor-layout { display:grid; grid-template-columns:minmax(0,1fr) minmax(270px,30%); gap:20px; align-items:start; }
.advisor-greeting { display:flex; gap:12px; align-items:center; color:var(--brand); }
.advisor-greeting h2 { margin:0; color:var(--heading); font-size:22px; }
.advisor-layout p { line-height:1.8; }
.advisor-layout .ac-tile { padding:22px; }
.answer { border-left:4px solid var(--brand); }
.answer summary { cursor:pointer; color:var(--muted); padding:8px 0; font-size:14px; }
.answer details p { white-space:pre-wrap; }
.jump { display:inline-flex; gap:8px; align-items:center; min-height:44px; }
.prompt { font:inherit; text-align:left; color:var(--text); display:flex; align-items:center; justify-content:space-between;
  gap:8px; border:1px solid var(--line); border-radius:var(--radius-sm); background:var(--surface-subtle);
  min-height:46px; cursor:pointer; padding:10px 12px; overflow-wrap:anywhere; }
.prompt:hover,.prompt:focus-visible { background:var(--brand-soft); color:var(--brand); border-color:var(--brand-line); }
.prompt svg { flex:none; }
@media (max-width:820px) { .advisor-layout { grid-template-columns:minmax(0,1fr); } .advisor-layout .ac-tile { padding:16px; } }
</style>
