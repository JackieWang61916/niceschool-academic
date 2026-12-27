package com.nsapi.niceschoolapi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nsapi.niceschoolapi.entity.Menu;
import com.nsapi.niceschoolapi.entity.Role;
import java.util.Set;
import java.util.List;

import org.apache.ibatis.annotations.Param;


public interface RoleMapper extends BaseMapper<Role> {

    void saveRoleMenus(@Param("roleId") String roleId,  @Param("menus") Set<Menu> menuSet);

    Role selectRoleById(@Param("roleId") String roleId);

    List<Role> lockRoles(@Param("ids") Set<String> ids);

    List<String> lockNameConflicts(@Param("name") String name, @Param("excludedId") String excludedId);

    int updateDetails(@Param("id") String id, @Param("name") String name, @Param("remarks") String remarks,
                      @Param("actorId") String actorId);

    int markDeleted(@Param("ids") Set<String> ids, @Param("actorId") String actorId);

    void dropRoleMenus(@Param("roleId") String roleId);

    void dropRoleUsers(@Param("roleId") String roleId);
}
