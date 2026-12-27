<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage, type ElTree } from 'element-plus'
import { getRoleEditor, menuTree, permissionSelection, saveRole, type RoleEditor, type Menu } from '../api/system'
import { confirmAction } from '../composables/list'
import { pages } from '../router/pages'
import { useEditor } from '../composables/editor'
import PageTitle from '../components/PageTitle.vue'
import LoadError from '../components/LoadError.vue'

const editor = ref<RoleEditor>()
const menus = ref<Menu[]>([])
const baseline = ref<string[]>([])
const current = computed(() => editor.value?.menus.filter(m => editor.value!.menuIds.includes(m.id)) || [])
const added = computed(() => current.value.filter(m => !baseline.value.includes(m.id)))
const removed = computed(() => editor.value?.menus.filter(m => baseline.value.includes(m.id) && !editor.value!.menuIds.includes(m.id)) || [])
const visible = computed(() => current.value.filter(m => m.href && m.isShow))
const actions = computed(() => current.value.filter(m => m.permission))
function roleNote(menu: Menu) {
  const required = pages[menu.href?.split('?')[0] || '']?.access
  return required && !required.includes('sys:') && !required.split('|').includes(editor.value?.name || '') ? '另需 ' + required.replace('|',' 或 ') : ''
}
function check(menu: Menu, state: {checkedKeys: (string|number)[]}) {
  if (!editor.value) return
  const keys = permissionSelection(editor.value.menus,editor.value.menuIds,menu.id,state.checkedKeys.includes(menu.id))
  editor.value.menuIds = keys
  tree.value?.setCheckedKeys(keys)
}
const tree = ref<InstanceType<typeof ElTree>>()
const { editing, loading, saving, problem, load, persist, back } = useEditor('role', async id => {
  editor.value = await getRoleEditor(id)
  baseline.value = [...editor.value.menuIds]
  menus.value = menuTree(editor.value.menus)
}, () => [editor.value?.name, editor.value?.remarks, editor.value?.menuIds])
async function submit() {
  const value = editor.value
  if (!value?.name.trim() || !tree.value) return ElMessage.warning('请填写角色名称')
  const ids = [...value.menuIds]
  if ((added.value.length || removed.value.length) && !await confirmAction(
    '角色“' + value.name + '”将新增 ' + added.value.length + ' 项，移除 ' + removed.value.length + ' 项。' +
    (removed.value.length ? '移除的权限将对该角色所有成员生效。' : ''), '确认授权范围')) return
  void persist(() => saveRole(value, ids))
}
</script>

<template>
  <div class="page-shell editor">
    <PageTitle group="系统管理" :title="editing ? '编辑角色' : '新增角色'" />
    <LoadError v-if="problem" :message="problem" @retry="load" />
    <el-card v-else shadow="never" v-loading="loading">
      <el-form v-if="editor" label-position="top" :disabled="saving" @submit.prevent="submit">
        <el-form-item label="角色名称" required>
          <el-input v-model.trim="editor.name" maxlength="40" :readonly="editor.builtIn" />
          <small v-if="editor.builtIn" class="muted">系统角色可以修改授权，名称固定。</small>
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="editor.remarks" type="textarea" maxlength="255" /></el-form-item>
        <p class="muted">勾选操作会补齐上级菜单。取消分组会同时取消该组下的已选权限。</p>
        <el-tree ref="tree" :data="menus" :props="{ label: 'name', children: 'children' }" node-key="id"
                 :default-checked-keys="baseline" @check="check" show-checkbox check-strictly default-expand-all>
          <template #default="{data}">{{ data.name }}<small v-if="data.permission"> · {{ data.permission }}</small></template>
        </el-tree>
        <section class="preview" aria-live="polite">
          <b>授权预览 · {{ visible.length }} 个页面 · {{ actions.length }} 项权限</b>
          <p>新增 {{ added.length }} 项 · 移除 {{ removed.length }} 项</p>
          <div class="actions">
            <el-tag v-for="m in added" :key="m.id" type="success">新增 {{ m.name }}</el-tag>
            <el-tag v-for="m in removed" :key="m.id" type="danger">移除 {{ m.name }}</el-tag>
          </div>
          <details>
            <summary>查看页面与权限明细</summary>
            <p v-for="m in visible" :key="m.id">{{ m.name }} <small>{{ roleNote(m) }}</small></p>
            <p v-for="m in actions" :key="'p'+m.id">{{ m.name }} · {{ m.permission }}</p>
            <p class="muted">页面访问还会校验账号实际持有的业务角色和权限。</p>
          </details>
        </section>
        <div class="actions">
          <el-button type="primary" native-type="submit" :loading="saving">保存授权</el-button>
          <el-button @click="back()">取消</el-button>
        </div>
      </el-form>
    </el-card>
  </div>
</template>
<style scoped>
.preview { margin:16px 0; padding:16px; border-radius:10px; background:var(--surface-subtle); overflow-wrap:anywhere; }
summary { cursor:pointer; padding:12px 0; }
.el-tree { --el-tree-node-content-height: 44px; max-height: 50vh; overflow: auto; margin-top: 14px; border: 1px solid var(--line); border-radius: 10px; }
small { color: var(--muted); margin-left: 6px; }
</style>
