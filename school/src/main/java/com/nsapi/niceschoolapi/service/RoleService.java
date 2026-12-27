package com.nsapi.niceschoolapi.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.nsapi.niceschoolapi.entity.Role;

import java.util.List;
import java.util.Set;


public interface RoleService extends IService<Role> {

    boolean saveRole(Role role);

    Role getRoleById(String id);

    boolean updateRole(Role role);

    boolean deleteRoles(Set<String> ids);

    List<Role> selectAll();
}
