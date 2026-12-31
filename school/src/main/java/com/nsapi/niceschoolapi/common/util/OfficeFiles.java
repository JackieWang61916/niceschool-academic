package com.nsapi.niceschoolapi.common.util;

import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

/** Shared limits for the document library and spreadsheet imports. No filesystem extraction. */
public final class OfficeFiles {
    private OfficeFiles() {}
    public static byte[] read(MultipartFile file,String suffix) throws IOException {
        require(file!=null && !file.isEmpty() && file.getSize()<=5L*1024*1024,"请选择不超过 5 MB 的文件");
        String name=Objects.toString(file.getOriginalFilename(),"").toLowerCase(Locale.ROOT);
        require(name.endsWith("."+suffix),"文件类型不匹配");
        byte[] content=file.getBytes();
        if ("pdf".equals(suffix)) {
            require(content.length>5 && content[0]=='%' && content[1]=='P' && content[2]=='D' && content[3]=='F',"PDF 格式无效");
            return content;
        }
        int total=0,count=0;
        boolean found=false;
        try(var in=new ZipInputStream(new ByteArrayInputStream(content))) {
            ZipEntry entry;
            byte[] buffer=new byte[8192];
            while((entry=in.getNextEntry())!=null) {
                String path=entry.getName().toLowerCase(Locale.ROOT);
                require(++count<=512 && !path.contains("vbaproject") && !path.contains("embeddings/") &&
                        !path.contains("externallinks/"),"不支持含宏、嵌入对象、外部工作簿或结构过多的文件");
                if (path.equals(suffix.equals("docx")?"word/document.xml":"xl/workbook.xml")) found=true;
                int n;
                while((n=in.read(buffer))>0) {
                    total+=n;
                    require(total<=20*1024*1024,"文档展开后超过 20 MB");
                }
            }
        }
        require(found,"文件不是有效的 Office 文档");
        return content;
    }
}
