<script setup lang="ts">
import { ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getMenuEditor, saveMenu, type MenuForm } from '../api/system'
import { pages } from '../router/pages'
import { useEditor } from '../composables/editor'
import PageTitle from '../components/PageTitle.vue'
import LoadError from '../components/LoadError.vue'

const parentId = String(useRoute().query.parentId || '') || undefined
const form = ref<MenuForm>({ name: '', sort: 1, parentId, href: '', permission: '', isShow: true, icon: '', bgColor: '#2563eb' })
const { editing, loading, saving, problem, load, persist, back } = useEditor('menu', async id => {
  if (!id) return
  const { name, icon, bgColor, href, isShow, sort, permission } = await getMenuEditor(id)
  form.value = { id, name, icon, bgColor, href, isShow, sort, permission }
}, () => form.value)
function submit() {
  const item = form.value
  if (!item.name.trim()) return ElMessage.warning('请填写菜单名称')
  if (item.href && !/^\/(?!\/)/.test(item.href)) return ElMessage.warning('请使用站内路径')
  if (editing && !Number.isInteger(item.sort)) return ElMessage.warning('请填写排序数字')
  void persist(() => saveMenu(item))
}
</script>

<template>
  <div class="page-shell editor">
    <PageTitle group="系统管理" :title="editing ? '编辑权限' : parentId ? '新增子菜单' : '新增权限'" />
    <LoadError v-if="problem" :message="problem" @retry="load" />
    <el-card v-else shadow="never" v-loading="loading">
      <el-form class="fields" label-position="top" :disabled="loading || saving" @submit.prevent="submit">
        <el-form-item label="菜单名称" required><el-input v-model.trim="form.name" maxlength="40" /></el-form-item>
        <el-form-item label="权限标识"><el-input v-model.trim="form.permission" maxlength="200" placeholder="例如 sys:user:list" /></el-form-item>
        <el-form-item class="wide" label="菜单地址">
          <el-select v-model="form.href" filterable allow-create clearable placeholder="选择页面，分组或按钮可留空" :value-on-clear="''">
            <el-option v-for="(item, href) in pages" :key="href" :value="href" :label="item.title + ' · ' + href" />
          </el-select>
        </el-form-item>
        <el-form-item label="图标"><el-input v-model="form.icon" maxlength="100" placeholder="图标名称" /></el-form-item>
        <el-form-item label="背景色"><el-color-picker v-model="form.bgColor" /></el-form-item>
        <el-form-item v-if="editing" label="排序" required><el-input-number v-model="form.sort" :min="0" :max="32767" :precision="0" /></el-form-item>
        <el-form-item label="导航显示"><el-switch v-model="form.isShow" active-text="显示" inactive-text="隐藏" /></el-form-item>
        <div class="actions wide">
          <el-button type="primary" :loading="saving" native-type="submit">保存</el-button>
          <el-button @click="back()">取消</el-button>
        </div>
      </el-form>
    </el-card>
  </div>
</template>
