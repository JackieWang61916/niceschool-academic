package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.annotation.SysLog;
import com.nsapi.niceschoolapi.common.config.MySysUser;
import com.nsapi.niceschoolapi.common.config.SchoolRoles;
import com.nsapi.niceschoolapi.common.util.ResponseEntity;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.*;

@RestController
@RequestMapping("/api/academic/assistant/documents")
@RequiresRoles(SchoolRoles.ADMIN)
public class PolicyController {
    private final PolicyReader reader;
    private final PolicyLibrary library;
    public PolicyController(PolicyReader reader,PolicyLibrary library) {this.reader=reader;this.library=library;}
    @PostMapping("/preview") public List<PolicyReader.Piece> preview(@RequestParam MultipartFile file) {
        return reader.read(file);
    }
    @PostMapping @SysLog("发布制度文档")
    public ResponseEntity publish(@RequestParam MultipartFile file,@RequestParam int document,@RequestParam int revision,
                                  @RequestParam String title,@RequestParam String origin,@RequestParam String keywords,
                                  @RequestParam String audience) {
        var edit=new PolicyLibrary.Edit(document,revision,title,origin,keywords,audience);
        return ResponseEntity.success("制度已发布").setAny("id",library.publish(MySysUser.loginName(),edit,reader.read(file)));
    }
    @GetMapping public List<Map<String,Object>> list() { return library.list(); }
    @GetMapping("/{id}/{version}") public List<PolicyReader.Piece> read(@PathVariable int id,@PathVariable int version) {
        return library.read(id,version);
    }
    @PostMapping("/activate") @SysLog("更改制度版本")
    public ResponseEntity activate(@RequestBody PolicyLibrary.Activate input) {
        library.activate(input);
        return ResponseEntity.success("版本设置已更新");
    }
}
