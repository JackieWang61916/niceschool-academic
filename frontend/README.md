# NiceSchool Vue 前端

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
