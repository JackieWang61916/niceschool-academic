package com.nsapi.niceschoolapi.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.nsapi.niceschoolapi.entity.User;

import java.util.Map;
import java.util.Set;


public interface UserService extends IService<User> {

    boolean upgradeLegacyPassword(String id, String oldHash, String oldSalt, char[] password);

    User findUserByLoginName(String name);

    User findUserById(String id);

    Map<String, User> findAuditUsers(Set<String> ids);

    void saveUser(User user, Set<String> roleIds);

    boolean updateUser(User user, Set<String> roleIds, String actorId);

    boolean updateProfile(User profile);

    boolean changePassword(String id, String oldPassword, String newPassword);

    boolean deleteUsers(Set<String> ids, String actorId);

    boolean lockUser(String id, String actorId);
}
