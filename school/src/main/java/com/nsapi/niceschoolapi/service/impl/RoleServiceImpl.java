package com.nsapi.niceschoolapi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.cache.MenuVisibilityCache;
import com.nsapi.niceschoolapi.common.cache.UserAuthorizationCache;
import com.nsapi.niceschoolapi.entity.Role;
import com.nsapi.niceschoolapi.entity.Menu;
import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.HashMap;
import java.util.HashSet;
import com.nsapi.niceschoolapi.mapper.RoleMapper;
import com.nsapi.niceschoolapi.service.RoleService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Collections;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;



@Service
@Transactional(rollbackFor = Exception.class)
public class RoleServiceImpl extends ServiceImpl<RoleMapper,Role> implements RoleService {

    @jakarta.annotation.Resource
    private MenuVisibilityCache visibilityCache;

    @jakarta.annotation.Resource
    private UserAuthorizationCache authorizationCache;

    @jakarta.annotation.Resource
    private JdbcTemplate db;

    /** Do not silently grant a missing permission when the caller omits an ancestor. */
    private void validateSelection(Set<Menu> menus) {
        if (menus == null || menus.isEmpty()) return;
        var selected = new HashSet<String>();
        for (var menu : menus) {
            WorkflowException.require(menu != null && StringUtils.isNotBlank(menu.getId()),"请选择有效菜单");
            selected.add(menu.getId());
        }
        var parents = new HashMap<String,String>();
        db.query("select id,parent_id from sys_menu where del_flag=false order by id for update",
                (org.springframework.jdbc.core.RowCallbackHandler) r -> parents.put(r.getString(1),r.getString(2)));
        for (String id : selected) {
            var visited = new HashSet<String>();
            for (String cursor = id; StringUtils.isNotBlank(cursor) && !"0".equals(cursor); cursor = parents.get(cursor)) {
                WorkflowException.require(visited.add(cursor) && parents.containsKey(cursor),"菜单层级已变化，请刷新后再试");
                WorkflowException.require(selected.contains(cursor),"请同时选择操作所属的上级权限和菜单");
            }
        }
    }

    @Override
    public boolean saveRole(Role role) {
        String name = StringUtils.trimToNull(role.getName());
        if (name == null || SchoolRoles.isBuiltIn(name) || !baseMapper.lockNameConflicts(name, null).isEmpty()) {
            return false;
        }
        validateSelection(role.getMenuSet());
        Role created = new Role();
        created.setName(name);
        created.setRemarks(role.getRemarks());
        baseMapper.insert(created);
        if(role.getMenuSet() != null && role.getMenuSet().size() > 0) {
            baseMapper.saveRoleMenus(created.getId(), role.getMenuSet());
        }
        visibilityCache.clear();
        authorizationCache.clear();
        return true;
    }

    @Override
    public Role getRoleById(String id) {
        return baseMapper.selectRoleById(id);
    }

    @Override
    public boolean updateRole(Role role) {
        String name = StringUtils.trimToNull(role.getName());
        List<Role> targets = baseMapper.lockRoles(Collections.singleton(role.getId()));
        if (name == null || targets.isEmpty()) {
            return false;
        }
        String currentName = targets.get(0).getName();
        if (!name.equals(currentName) && (SchoolRoles.isBuiltIn(currentName) || SchoolRoles.isBuiltIn(name)
                || !baseMapper.lockNameConflicts(name, role.getId()).isEmpty())) {
            return false;
        }
        validateSelection(role.getMenuSet());
        if (baseMapper.updateDetails(role.getId(), name, role.getRemarks(), MySysUser.id()) != 1) {
            return false;
        }
        baseMapper.dropRoleMenus(role.getId());
        if(role.getMenuSet() != null && role.getMenuSet().size() > 0) {
            baseMapper.saveRoleMenus(role.getId(), role.getMenuSet());
        }
        visibilityCache.clear();
        authorizationCache.clear();
        return true;
    }

    @Override
    public boolean deleteRoles(Set<String> ids) {
        if (ids.isEmpty()) {
            return false;
        }
        List<Role> targets = baseMapper.lockRoles(ids);
        if (targets.size() != ids.size() || targets.stream().anyMatch(r -> SchoolRoles.isBuiltIn(r.getName()))) {
            return false;
        }
        if (baseMapper.markDeleted(ids, MySysUser.id()) != ids.size()) {
            throw new IllegalStateException("角色删除状态已变化");
        }
        for (Role target : targets) {
            baseMapper.dropRoleMenus(target.getId());
            baseMapper.dropRoleUsers(target.getId());
        }
        visibilityCache.clear();
        authorizationCache.clear();
        return true;
    }

    @Override
    public List<Role> selectAll() {
        QueryWrapper wrapper = new QueryWrapper();
        wrapper.eq("del_flag",false);
        return baseMapper.selectList(wrapper);
    }
}
