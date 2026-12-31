<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { kinds,roles,permissions,conditions,type Dashboard,type Definition } from '../api/workflows'
import { actions } from '../api/requests'
import { localMinute } from '../api/registration'
import { send,useCommand } from '../api/academy'
const props=defineProps<{board:Dashboard}>()
const emit=defineEmits<{refresh:[]}>()
const kind=ref('GRADE')
const spec=ref<Definition>()
const pinned=computed(()=>props.board.templates?.find(x=>x.kind===kind.value))
const classic=computed(()=>kind.value in actions)
const {busy,run}=useCommand()
watch(pinned,v=>{if(v)spec.value=JSON.parse(JSON.stringify(v))},{immediate:true})
const addable=computed(()=>kind.value==='ROOM'?[]:['FACULTY','ADVISER'].filter(r=>!spec.value?.steps.some(s=>s.role===r)))
function move(i:number,d:number) {
  const steps=spec.value!.steps
  steps.splice(i+d,0,steps.splice(i,1)[0])
}
function append(role:string) {
  spec.value!.steps.splice(-1,0,{role,condition:'ALWAYS',hours:48,all:false})
}
async function publish() {
  if(await run(()=>send('workflows/template',spec.value),'发布新流程？已提交的申请保留原版本。')) emit('refresh')
}
</script>
<template>
  <section v-if="spec" class="ac-stack">
    <div class="ac-split"><h2>流程设计</h2><el-tag>第 {{ spec.version }} 版{{ spec.version?'':'（内置）' }}</el-tag></div>
    <div class="ac-row"><el-select v-model="kind" aria-label="配置事项类型">
      <el-option v-for="(label,k) in kinds" :key="k" :value="k" :label="label"/>
    </el-select><el-button v-for="r in addable" :key="r" @click="append(r)">添加{{ roles[r] }}</el-button></div>
    <span class="ac-note">保留必要审批人，教务处始终最后处理。{{ classic?'原学籍入口按顺序办理，可调整节点和顺序。':'未勾选会签时，任一有权审批人通过即可进入下一步。' }}</span>
    <div class="ac-row"><template v-for="(n,i) in spec.steps" :key="n.role">
      <span v-if="i">→</span><el-tag size="large">{{ roles[n.role] }}{{ n.all?'（会签）':'' }}</el-tag>
    </template></div>
    <article class="ac-tile" v-for="(n,i) in spec.steps" :key="n.role">
      <div class="ac-split">
        <h3>{{ i+1 }}　{{ roles[n.role] }}</h3>
        <div class="ac-row" v-if="n.role!=='REGISTRAR'">
          <el-button :disabled="i===0" @click="move(i,-1)">上移</el-button>
          <el-button :disabled="i>=spec.steps.length-2" @click="move(i,1)">下移</el-button>
          <el-button type="danger" plain @click="spec.steps.splice(i,1)">移除</el-button>
        </div>
      </div>
      <div class="ac-row" v-if="!classic">
        <label>办理时限 <el-input-number :min="1" :max="720" v-model="n.hours" aria-label="小时数"/> 小时</label>
        <el-checkbox v-model="n.all" v-if="n.role!=='INSTRUCTOR'">全部审批人会签</el-checkbox>
        <el-select v-if="permissions.includes(spec.kind) && n.role==='ADVISER'" v-model="n.condition" aria-label="辅导员分支条件">
          <el-option v-for="(label,k) in conditions" :key="k" :label="label" :value="k"/>
        </el-select>
      </div>
    </article>
    <div class="ac-row"><el-button type="primary" :loading="busy" @click="publish">发布流程</el-button>
      <el-button @click="spec=JSON.parse(JSON.stringify(pinned))">恢复当前版本</el-button>
    </div>
    <details><summary>发布历史</summary><p v-for="v in board.history.filter(h=>h.kind===kind)" :key="v.version">第 {{ v.version }} 版 · {{ v.author }} · {{ localMinute(v.created) }}</p></details>
  </section>
</template>
