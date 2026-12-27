package com.nsapi.niceschoolapi.controller;

import com.google.code.kaptcha.impl.DefaultKaptcha;
import com.nsapi.niceschoolapi.entity.ShowMenuVo;
import com.nsapi.niceschoolapi.service.MenuService;
import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.util.Constants;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import org.apache.commons.lang3.StringUtils;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authc.UsernamePasswordToken;
import org.apache.shiro.authc.AccountException;
import org.apache.shiro.authc.CredentialsException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import org.apache.shiro.subject.Subject;

import javax.imageio.ImageIO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.*;

@Controller
public class LoginController {

    public final static String LOGIN_TYPE = "loginType";

    @Autowired
    @Qualifier("captchaProducer")
    DefaultKaptcha captchaProducer;//验证码

    @Autowired
    MenuService menuService;

    //枚举
    public enum LoginTypeEnum {
        PAGE,ADMIN;
    }

    @GetMapping({"admin", "admin/index"})
    public String adminIndex(HttpSession session) {
        if (SecurityUtils.getSubject().isAuthenticated()) return "redirect:/index";
        session.setAttribute(LOGIN_TYPE, LoginTypeEnum.ADMIN);
        return "redirect:/toLogin";
    }

    @GetMapping("toLogin")
    public String toLogin(HttpSession session) {
        return LoginTypeEnum.ADMIN.equals(session.getAttribute(LOGIN_TYPE)) ? PageController.APP : "redirect:/home";
    }

    @GetMapping("index")
    public String index() {
        return PageController.APP;
    }

    @RequestMapping("/getCaptcha")
    public void getCaptcha(HttpServletRequest request, HttpServletResponse response) throws IOException {
        //设置页面不缓存
        response.setHeader("Pragma", "no-cache");
        response.setHeader("Cache-Control", "no-cache");
        response.setDateHeader("Expires", 0);
        String verifyCode = captchaProducer.createText();
        //将验证码放到HttpSession里面
        request.getSession().setAttribute(Constants.VALIDATE_CODE, verifyCode);
        //设置输出的内容的类型为JPEG图像
        response.setContentType("image/jpeg");
        BufferedImage bufferedImage = captchaProducer.createImage(verifyCode);
        //写给浏览器
        ImageIO.write(bufferedImage, "JPEG", response.getOutputStream());
    }

    @PostMapping("admin/login")
    @SysLog("用户登录")
    @ResponseBody
    public ResponseEntity adminLogin(HttpServletRequest request) {
        String username = request.getParameter("username");
        String password = request.getParameter("password");
        String rememberMe = request.getParameter("rememberMe");
        String code = request.getParameter("code");
        if (StringUtils.isBlank(username) || StringUtils.isBlank(password)) {
            return ResponseEntity.failure("用户名或密码不能为空");
        }
        HttpSession session = request.getSession(false);
        String expected = session == null ? null : (String) session.getAttribute(Constants.VALIDATE_CODE);
        if (session != null) {
            session.removeAttribute(Constants.VALIDATE_CODE);
        }
        if (StringUtils.isBlank(expected) || !expected.equalsIgnoreCase(code)) {
            return ResponseEntity.failure("验证码错误或已过期");
        }
        // Keep the login mode, but do not promote the pre-login session to an authenticated one.
        Object loginType = session.getAttribute(LOGIN_TYPE);
        session.invalidate();
        Subject subject = SecurityUtils.getSubject();
        if (loginType != null) {
            subject.getSession().setAttribute(LOGIN_TYPE, loginType);
        }
        UsernamePasswordToken token = new UsernamePasswordToken(username, password, Boolean.parseBoolean(rememberMe));
        try {
            subject.login(token);
            return new ResponseEntity().setSuccess(true).setAny("url", "index");
        } catch (AccountException | CredentialsException e) {
            return ResponseEntity.failure("账号或密码错误，或账号暂不可用");
        } finally {
            token.clear();
        }
    }

    @RequestMapping("admin/main")
    public String main() {
        return PageController.APP;
    }

    /***
     * 获得用户所拥有的菜单列表
     * @return
     */
    @RequestMapping("/admin/user/getUserMenu")
    @ResponseBody
    public List<ShowMenuVo> getUserMenu(){
        String userId = MySysUser.id();
        List<ShowMenuVo> list = menuService.getShowMenuByUser(userId);
        return list;
    }

    @PostMapping("systemLogout")
    @SysLog("退出系统")
    public String logOut(){
        SecurityUtils.getSubject().logout();
        return "redirect:/home";
    }

}
