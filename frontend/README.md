# NiceSchool Academic 前端

前端使用 Vue 3、Vue Router、Element Plus 和 TypeScript。开发时由 Vite 在同源地址代理后端，部署时静态资源与 Spring Boot 一起发布。

## 开发环境

先按[根目录的说明](../README.md)启动后端。另开终端进入 `frontend/` 目录。

```sh
npm ci
npm run dev
```

访问 [本地门户](http://127.0.0.1:5173/) 或 [登录页](http://127.0.0.1:5173/#/login)。默认代理地址为 `http://127.0.0.1:8080`，需要调整时，在启动 Vite 前设置环境变量。

```powershell
$env:VITE_BACKEND_URL = 'http://127.0.0.1:18080'
npm run dev
```

## 校验与构建

```sh
npm run typecheck
npm test
npm run build
```

产物位于 `dist/`。生产入口位于 `/static/ui/index.html`，应用从站点根路径进入。开发、测试和生产环境都没有前端内置账号。

## 添加页面

1. 在 `src/views/` 创建视图，在 `src/api/` 封装请求。分页列表可复用 `useList`、`ListPager`、`LoadError` 和 `OrgPicker`。
2. 在 `src/router/index.ts` 注册懒加载路由，并在 `src/router/pages.ts` 映射数据库菜单地址、标题和显示条件。角色与操作权限在服务端独立验证。
3. 在 Spring Boot 控制器中保留角色或权限检查，并给菜单页面返回统一入口。读写数据的接口仍独立返回 JSON 或约定的结果文本。
4. 增加测试并运行上述命令。新增公开页面还需检查匿名访问策略。

## 交互组件

- `useList` 处理分页与乱序响应，`rememberFilters` 仅在当前会话内存中恢复筛选条件。不要把人员档案、口令或成绩写入浏览器持久存储。
- `EditorDrawer` 配合 `useUnsaved` 保护编辑状态。列表、弹窗和详情页都要验证离开与重复提交行为。
- `WeekGrid` 复用于选课预览、个人课表和排课。拖放操作也能通过按钮和表单完成。
- `useGradeWorkbook` 维护每行草稿版本，在页码或修读学期变更前完成同步。正式成绩由服务端计算。
- [业务验收说明](../docs/workflows.md)列出角色、状态转换及关键回归场景。

## 外观与移动端

- 点击右上角调色板即可预览和保存。默认校园蓝、跟随系统、宋体标题、标准表格密度及图标线宽。自定义浅色会适当加深实心按钮底色。选择“恢复默认”仅影响当前账号或当前公开页面。
- 偏好按账号存入同源浏览器的 `localStorage`，同一账号的多个标签页会同步。浏览器禁止存储时只在本次页面内生效。新设备或不同访问地址的设置互相独立。
- 横向导航根据可用宽度收纳功能。手机端保留常用入口，其他菜单从“全部”打开。菜单内容仍来自原权限树和已授权的课表入口。
- 首页周课表在有周末课程时扩展为七天。课表下方仍可查看成绩、公告和作息。点击“完整课表”查看全部节次。
- 选退课可切换卡片或表格视图。窄屏学生端默认卡片。卡片沿用筛选、列显示、名额和冲突校验，切回表格可以按列排序。
- 手机上点“筛选条件”展开表单。成绩录入保留一套输入控件和草稿，按学生重排为双列输入，成绩复核保留多选和更正前后对照。

### 本地资源与主题开发

配色及偏好逻辑见 [appearance.ts](src/composables/appearance.ts)，公共样式在 [styles](src/styles) 下。表格、抽屉、弹窗和图标都使用同一组主题变量，新增页面请优先使用语义颜色，避免硬编码背景色。图标从 [icons.ts](src/icons.ts) 按需导入单个 [Tabler Icons Vue](https://github.com/tabler/tabler-icons/tree/main/packages/icons-vue) 模块。

[Inter](https://github.com/rsms/inter) 用于西文和等宽数字。[Noto Sans SC 与 Noto Serif SC](https://github.com/notofonts/noto-cjk) 的界面字形根据前端静态文案生成本地 WOFF2 子集，分别用于正文和标题，罕见字和动态内容由系统字体补齐。字体与图标的原始许可保存在 [public/licenses](public/licenses)。前端运行时不依赖第三方字体或图标 CDN。

常规构建直接使用已提交的资源。更换字体或大幅调整中文文案时，可按 [subset-fonts.py](tools/subset-fonts.py) 文件头的版本说明，在安装 FontTools 和 Brotli 的环境中重新生成字形与许可文件。字体清单不读取业务库、日志或表单数据。

登录和门户使用同一个 [CampusPhoto](src/components/CampusPhoto.vue) 组件，视口宽度不超过 800px 时优先加载小图。两档 WebP 和字体会带构建指纹并使用静态缓存，JPEG 保留作兼容回退。

## 教学运行模块

统一页面入口为 [AcademicPage](src/components/AcademicPage.vue)，复用标题、重试、加载及自适应表格。业务源码位于 [views/academic](src/views/academic)。[academy.ts](src/api/academy.ts) 提供类型化请求、状态保护和提交确认。已有手动排课请求仍在 [academic.ts](src/api/academic.ts)。新功能的书签映射、角色约束和页面组件需同步登记到路由。新增接口由后端再次校验当前用户。

教学分析仅在存在图表数据时加载 ECharts 和 SVG 渲染器。每张图附带可键盘展开的数值表。学业报告仅在用户操作时生成本地 CSV。教务助手的最近提问保留在组件内存中，切换身份时清空。
