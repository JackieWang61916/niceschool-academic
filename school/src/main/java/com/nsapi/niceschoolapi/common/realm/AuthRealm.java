package com.nsapi.niceschoolapi.common.realm;

import com.nsapi.niceschoolapi.controller.LoginController;
import com.nsapi.niceschoolapi.entity.Menu;
import com.nsapi.niceschoolapi.entity.Role;
import com.nsapi.niceschoolapi.entity.User;
import com.nsapi.niceschoolapi.common.exception.UserTypeAccountException;
import com.nsapi.niceschoolapi.service.UserService;
import com.nsapi.niceschoolapi.common.util.PasswordStorage;
import org.apache.commons.lang3.StringUtils;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authc.*;
import org.apache.shiro.authz.AuthorizationInfo;
import org.apache.shiro.authz.SimpleAuthorizationInfo;
import org.apache.shiro.realm.AuthorizingRealm;
import org.apache.shiro.subject.PrincipalCollection;
import org.apache.shiro.subject.SimplePrincipalCollection;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.io.Serializable;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

@Component(value = "authRealm")
public class AuthRealm extends AuthorizingRealm {


    @Autowired
    @Lazy
    private UserService userService;

    public AuthRealm() {
        setAuthorizationCachingEnabled(false);
        setAuthenticationCachingEnabled(false);
        setCredentialsMatcher((token, info) -> {
            char[] password = ((UsernamePasswordToken) token).getPassword();
            PasswordStorage.Stored stored = (PasswordStorage.Stored) info.getCredentials();
            if (!PasswordStorage.matches(password, stored.digest(), stored.salt())) return false;
            ShiroUser principal = (ShiroUser) info.getPrincipals().getPrimaryPrincipal();
            return !PasswordStorage.legacy(stored.digest(), stored.salt())
                    || userService.upgradeLegacyPassword(principal.getId(), stored.digest(), stored.salt(), password);
        });
    }

    @Override
    protected AuthorizationInfo doGetAuthorizationInfo(PrincipalCollection principals) {
        ShiroUser shiroUser = (ShiroUser)principals.getPrimaryPrincipal();
        User user = userService.findUserById(shiroUser.getId());
        SimpleAuthorizationInfo info = new SimpleAuthorizationInfo();
        if (user == null || !Objects.equals(user.getLoginName(), shiroUser.getloginName())
                || Boolean.TRUE.equals(user.getLocked()) || Boolean.TRUE.equals(user.getDelFlag())) {
            return info;
        }
        Set<Role> roles = user.getRoleLists();
        Set<String> roleNames = new HashSet();
        for (Role role : roles) {
            if(StringUtils.isNotBlank(role.getName())){
                roleNames.add(role.getName());
            }
        }
        Set<Menu> menus = user.getMenus();
        Set<String> permissions =  new HashSet();
        for (Menu menu : menus) {
            if(StringUtils.isNotBlank(menu.getPermission())){
                permissions.add(menu.getPermission());
            }
        }
        info.setRoles(roleNames);
        info.setStringPermissions(permissions);
        return info;
    }

    @Override
    protected AuthenticationInfo doGetAuthenticationInfo(AuthenticationToken authenticationToken) throws AuthenticationException {
        UsernamePasswordToken token = (UsernamePasswordToken) authenticationToken;
        String username = (String)token.getPrincipal();
        User user = userService.findUserByLoginName(username);
        if(user == null || Boolean.TRUE.equals(user.getDelFlag())) {
            throw new UnknownAccountException();//没找到帐号
        }
        if(Boolean.TRUE.equals(user.getLocked())) {
            throw new LockedAccountException(); //帐号锁定
        }
        org.apache.shiro.session.Session session = SecurityUtils.getSubject().getSession(false);
        Object attribute = session == null ? null : session.getAttribute(LoginController.LOGIN_TYPE);
        LoginController.LoginTypeEnum loginType = attribute == null ? null : (LoginController.LoginTypeEnum)attribute;
        if(LoginController.LoginTypeEnum.ADMIN.equals(loginType)) {
            if(!Boolean.TRUE.equals(user.getAdminUser())) {
                throw new UserTypeAccountException(); //帐号不是后台账户
            }
        }
        return new SimpleAuthenticationInfo(
                new ShiroUser(user.getId(), user.getLoginName(), user.getNickName(), user.getIcon()),
                new PasswordStorage.Stored(user.getPassword(), user.getSalt()), getName());
    }

    public void removeUserAuthorizationInfoCache(String username) {
        SimplePrincipalCollection pc = new SimplePrincipalCollection();
        pc.add(username, super.getName());
        super.clearCachedAuthorizationInfo(pc);
    }

    /**
     * 自定义Authentication对象，使得Subject除了携带用户的登录名外还可以携带更多信息.
     */
    public static class ShiroUser implements Serializable {

        private static final long serialVersionUID = -1373760761780840081L;

        public String id;
        public String loginName;
        public String nickName;
        public String icon;

        public ShiroUser(String id, String loginName, String nickName,String icon) {
            this.id = id;
            this.loginName = loginName;
            this.nickName = nickName;
            this.icon=icon;
        }

        public String getloginName() {
            return loginName;
        }
        public String getNickName() {
            return nickName;
        }
        public String getIcon() {
            return icon;
        }
        public String getId() {
            return id;
        }



        /**
         * 本函数输出将作为默认的<shiro:principal/>输出.
         */
        @Override
        public String toString() {
            return nickName;
        }

        /**
         * 重载hashCode,只计算loginName;
         */
        @Override
        public int hashCode() {
            return Objects.hashCode(loginName);
        }

        /**
         * 重载equals,只计算loginName;
         */
        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (obj == null) {
                return false;
            }
            if (getClass() != obj.getClass()) {
                return false;
            }
            ShiroUser other = (ShiroUser) obj;
            if (loginName == null) {
                return other.loginName == null;
            } else return loginName.equals(other.loginName);
        }
    }
}
