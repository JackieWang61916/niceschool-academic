<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, type ElTree } from 'element-plus'
import { getRoleEditor, menuTree, saveRole, type RoleEditor, type Menu } from '../api/system'
import { useEditor } from '../composables/editor'
import PageTitle from '../components/PageTitle.vue'
import LoadError from '../components/LoadError.vue'

const editor = ref<RoleEditor>()
const menus = ref<Menu[]>([])
const tree = ref<InstanceType<typeof ElTree>>()
const { editing, loading, saving, problem, load, persist, back } = useEditor('role', async id => {
  editor.value = await getRoleEditor(id)
  menus.value = menuTree(editor.value.menus)
}, () => [editor.value?.name, editor.value?.remarks, editor.value?.menuIds])
function submit() {
  const value = editor.value
  if (!value?.name.trim() || !tree.value) return ElMessage.warning('请填写角色名称')
  const ids = tree.value.getCheckedKeys().map(String)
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
        <p class="muted">菜单和操作权限分别勾选。需要在导航中分组显示时，请同时勾选上级菜单。</p>
        <el-tree ref="tree" :data="menus" :props="{ label: 'name', children: 'children' }" node-key="id"
                 :default-checked-keys="editor.menuIds" show-checkbox check-strictly default-expand-all>
          <template #default="{data}">{{ data.name }}<small v-if="data.permission"> · {{ data.permission }}</small></template>
        </el-tree>
        <div class="actions">
          <el-button type="primary" native-type="submit" :loading="saving">保存授权</el-button>
          <el-button @click="back()">取消</el-button>
        </div>
      </el-form>
    </el-card>
  </div>
</template>
<style scoped>
.el-tree { --el-tree-node-content-height: 44px; max-height: 50vh; overflow: auto; margin-top: 14px; border: 1px solid var(--line); border-radius: 10px; }
small { color: var(--muted); margin-left: 6px; }
</style>
