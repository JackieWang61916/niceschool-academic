package com.nsapi.niceschoolapi.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.nsapi.niceschoolapi.mapper.UserMapper;
import com.nsapi.niceschoolapi.entity.User;
import com.nsapi.niceschoolapi.service.UserService;
import com.nsapi.niceschoolapi.common.util.Encodes;
import com.nsapi.niceschoolapi.common.util.PasswordStorage;
import com.nsapi.niceschoolapi.common.exception.InvalidAccountException;
import com.nsapi.niceschoolapi.common.cache.UserAuthorizationCache;
import com.nsapi.niceschoolapi.common.cache.MenuVisibilityCache;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;


@Service
@Transactional(rollbackFor = Exception.class)
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    private static final int AUDIT_USER_BATCH_SIZE = 100;

    @jakarta.annotation.Resource
    private UserAuthorizationCache authorizationCache = new UserAuthorizationCache();

    @jakarta.annotation.Resource
    private MenuVisibilityCache visibilityCache = new MenuVisibilityCache();

    @Override
    public User findUserByLoginName(String name) {
        if (StringUtils.isBlank(name)) {
            return null;
        }
        Map<String,Object> map = new HashMap<>();
        map.put("loginName", name);
        return baseMapper.selectUserByMap(map);
    }

    @Override
    public User findUserById(String id) {
        if (StringUtils.isBlank(id)) {
            return null;
        }
        return authorizationCache.getOrLoad(id, () -> {
            Map<String,Object> map = new HashMap<>();
            map.put("id", id);
            return baseMapper.selectUserByMap(map);
        });
    }

    @Override
    public Map<String, User> findAuditUsers(Set<String> ids) {
        Map<String, User> users = new HashMap<>();
        List<String> requested = new ArrayList<>(ids);
        for (int start = 0; start < requested.size(); start += AUDIT_USER_BATCH_SIZE) {
            int end = Math.min(start + AUDIT_USER_BATCH_SIZE, requested.size());
            for (UserMapper.AuditUser row : baseMapper.selectAuditUsers(requested.subList(start, end))) {
                User user = row.user;
                if (StringUtils.isBlank(user.getNickName())) {
                    user.setNickName(user.getLoginName());
                }
                users.put(row.requestedId, user);
            }
        }
        return users;
    }

    private void checkIdentifiers(User user) {
        Set<String> identifiers = new LinkedHashSet<>();
        for (String identifier : new String[] {user.getLoginName(), user.getTel(), user.getEmail()}) {
            if (StringUtils.isNotBlank(identifier)) {
                identifiers.add(identifier);
            }
        }
        if (!identifiers.isEmpty() && !baseMapper.lockIdentifierConflicts(identifiers, user.getId()).isEmpty()) {
            throw new InvalidAccountException("登录名、手机号或邮箱已被其他账户使用");
        }
    }

    @Override
    public void saveUser(User user, Set<String> roleIds) {
        if (StringUtils.isBlank(user.getLoginName())) {
            throw new InvalidAccountException("登录名不能为空");
        }
        if (StringUtils.isBlank(user.getPassword()) || user.getPassword().length() < 6) {
            throw new InvalidAccountException("初始密码不能少于6位");
        }
        checkIdentifiers(user);
        Encodes.entryptPassword(user);
        baseMapper.insert(user);
        insertRoles(user.getId(), roleIds);
        authorizationCache.clear();
        visibilityCache.clear();
    }

    @Override
    public boolean updateUser(User user, Set<String> roleIds, String actorId) {
        checkIdentifiers(user);
        if (baseMapper.updateAccount(user, actorId) != 1) {
            return false;
        }
        baseMapper.dropUserRolesByUserId(user.getId());
        insertRoles(user.getId(), roleIds);
        authorizationCache.clear();
        visibilityCache.clear();
        return true;
    }

    private void insertRoles(String userId, Set<String> roleIds) {
        if (roleIds == null || roleIds.isEmpty() || baseMapper.saveUserRoles(userId, roleIds) != roleIds.size()) {
            throw new InvalidAccountException("所选角色不存在或已删除");
        }
    }

    @Override
    public boolean updateProfile(User profile) {
        checkIdentifiers(profile);
        boolean changed = baseMapper.updateProfile(profile) == 1;
        if (changed) {
            authorizationCache.clear();
            visibilityCache.clear();
        }
        return changed;
    }

    @Override
    public boolean changePassword(String id, String oldPassword, String newPassword) {
        User account = baseMapper.selectById(id);
        if (account == null || Boolean.TRUE.equals(account.getLocked()) || Boolean.TRUE.equals(account.getDelFlag())
                || StringUtils.isAnyBlank(account.getPassword(), account.getSalt())) {
            return false;
        }
        String oldHash = account.getPassword();
        String oldSalt = account.getSalt();
        if (!PasswordStorage.matches(oldPassword.toCharArray(), oldHash, oldSalt)) {
            return false;
        }
        User credentials = new User();
        credentials.setPassword(newPassword);
        Encodes.entryptPassword(credentials);
        boolean changed = baseMapper.changePassword(id, oldHash, oldSalt, credentials.getPassword(), credentials.getSalt()) == 1;
        if (changed) {
            authorizationCache.clear();
            visibilityCache.clear();
        }
        return changed;
    }

    @Override
    public boolean upgradeLegacyPassword(String id, String oldHash, String oldSalt, char[] password) {
        if (!PasswordStorage.legacy(oldHash, oldSalt) || !PasswordStorage.matches(password, oldHash, oldSalt)) return false;
        PasswordStorage.Stored next = PasswordStorage.hash(password);
        if (baseMapper.changePassword(id, oldHash, oldSalt, next.digest(), next.salt()) == 1) {
            authorizationCache.clear();
            visibilityCache.clear();
            return true;
        }
        // A concurrent password change or account lock must also apply to this login.
        User current = baseMapper.selectById(id);
        return current != null && !Boolean.TRUE.equals(current.getLocked()) && !Boolean.TRUE.equals(current.getDelFlag())
                && PasswordStorage.matches(password, current.getPassword(), current.getSalt());
    }

    @Override
    public boolean deleteUsers(Set<String> ids, String actorId) {
        if (ids.isEmpty() || baseMapper.lockDeletableUsers(ids).size() != ids.size()) {
            return false;
        }
        if (baseMapper.deleteUsers(ids, actorId) != ids.size()) {
            throw new IllegalStateException("账户删除状态已变化");
        }
        authorizationCache.clear();
        visibilityCache.clear();
        return true;
    }

    @Override
    public boolean lockUser(String id, String actorId) {
        boolean changed = baseMapper.toggleLock(id, actorId) == 1;
        if (changed) {
            authorizationCache.clear();
            visibilityCache.clear();
        }
        return changed;
    }


}
