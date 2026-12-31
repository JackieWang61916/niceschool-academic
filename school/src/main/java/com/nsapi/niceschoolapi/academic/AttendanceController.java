package com.nsapi.niceschoolapi.academic;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;
import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.*;

@RestController
@RequestMapping("/api/academic/attendance")
public class AttendanceController {
    private final Attendance attendance;
    public AttendanceController(Attendance attendance) {this.attendance=attendance;}
    private String login() {return MySysUser.loginName();}
    @GetMapping("/teaching") @RequiresRoles(SchoolRoles.TEACHER)
    public Map<String,Object> teaching() {return attendance.teaching(login());}
    @GetMapping("/mine") @RequiresRoles(SchoolRoles.STUDENT)
    public List<Map<String,Object>> mine() {return attendance.mine(login());}
    @GetMapping("/scores") @RequiresRoles(SchoolRoles.TEACHER)
    public List<Map<String,Object>> scores(@RequestParam int tcid) {return attendance.scores(login(),tcid);}
    @GetMapping("/{id}/roster") @RequiresRoles(SchoolRoles.TEACHER)
    public List<Map<String,Object>> roster(@PathVariable int id) {return attendance.roster(login(),id);}
    @PostMapping @RequiresRoles(SchoolRoles.TEACHER) @SysLog("发起课堂签到")
    public ResponseEntity start(@RequestBody Attendance.Start input) {
        return ResponseEntity.success("已发起课堂签到").setAny("id",attendance.start(login(),input));
    }
    @PostMapping("/{id}/code") @RequiresRoles(SchoolRoles.TEACHER)
    public Map<String,Object> code(@PathVariable int id) throws Exception {
        var token=attendance.code(login(),id);
        String link=ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString()+
                "/#/home/attendance?roll="+id+"&ticket="+token.code();
        var qr=new QRCodeWriter().encode(link,BarcodeFormat.QR_CODE,320,320);
        var image=new BufferedImage(qr.getWidth(),qr.getHeight(),BufferedImage.TYPE_BYTE_BINARY);
        for (int y=0;y<qr.getHeight();y++) for (int x=0;x<qr.getWidth();x++)
            image.setRGB(x,y,qr.get(x,y)?0xff000000:0xffffffff);
        var png=new ByteArrayOutputStream();
        ImageIO.write(image,"png",png);
        return Map.of("code",token.code(),"until",token.until(),"png",Base64.getEncoder().encodeToString(png.toByteArray()));
    }
    @PostMapping("/{id}/close") @RequiresRoles(SchoolRoles.TEACHER) @SysLog("结束签到")
    public ResponseEntity close(@PathVariable int id) {
        attendance.finish(login(),id);
        return ResponseEntity.success("已结束签到");
    }
    @PostMapping("/sign") @RequiresRoles(SchoolRoles.STUDENT) @SysLog("课堂签到")
    public ResponseEntity sign(@RequestBody Attendance.Sign input) {
        attendance.sign(login(),input);
        return ResponseEntity.success("签到成功");
    }
    @PostMapping("/leave") @RequiresRoles(SchoolRoles.STUDENT) @SysLog("课堂请假")
    public ResponseEntity leave(@RequestBody Attendance.Leave input) {
        attendance.leave(login(),input);
        return ResponseEntity.success("请假申请已提交");
    }
    @PostMapping("/review") @RequiresRoles(SchoolRoles.TEACHER) @SysLog("考勤核对")
    public ResponseEntity review(@RequestBody Attendance.Review input) {
        attendance.review(login(),input);
        return ResponseEntity.success("考勤已更新");
    }
}
