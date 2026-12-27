package com.nsapi.niceschoolapi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nsapi.niceschoolapi.entity.User;
import org.apache.ibatis.annotations.Param;

import java.util.Map;
import java.util.Set;
import java.util.List;



public interface UserMapper extends BaseMapper<User> {

    User selectUserByMap(Map<String,Object> map);

    List<AuditUser> selectAuditUsers(@Param("ids") List<String> ids);

    class AuditUser {
        public String requestedId;
        public User user;
    }

    List<String> lockIdentifierConflicts(@Param("identifiers") Set<String> identifiers,
                                         @Param("excludedId") String excludedId);

    int saveUserRoles(@Param("userId") String id, @Param("roleIds") Set<String> roleIds);

    void dropUserRolesByUserId(@Param("userId")String id);

    int updateAccount(@Param("user") User user, @Param("actorId") String actorId);

    int updateProfile(User profile);

    int changePassword(@Param("id") String id, @Param("oldHash") String oldHash,
                       @Param("oldSalt") String oldSalt, @Param("newHash") String newHash,
                       @Param("newSalt") String newSalt);

    List<String> lockDeletableUsers(@Param("ids") Set<String> ids);

    int deleteUsers(@Param("ids") Set<String> ids, @Param("actorId") String actorId);

    int toggleLock(@Param("id") String id, @Param("actorId") String actorId);
}
