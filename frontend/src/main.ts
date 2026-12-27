import { createApp } from 'vue'
import { ElLoading } from 'element-plus'
import 'element-plus/theme-chalk/base.css'
import 'element-plus/theme-chalk/el-loading.css'
import 'element-plus/theme-chalk/el-message.css'
import 'element-plus/theme-chalk/el-message-box.css'
import './styles/typography.css'
import './styles/tokens.css'
import './styles/element-theme.css'
import './styles/global.css'
import App from './App.vue'
import { router } from './router'

createApp(App).use(router).use(ElLoading).mount('#app')
