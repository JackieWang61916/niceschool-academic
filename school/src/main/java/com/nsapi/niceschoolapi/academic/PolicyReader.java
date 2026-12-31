package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import com.nsapi.niceschoolapi.common.util.OfficeFiles;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.*;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.util.*;
import java.util.concurrent.Semaphore;

import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Component
public class PolicyReader {
    public record Piece(String locator,String content) {}
    private final Semaphore parsing=new Semaphore(1);

    public List<Piece> read(MultipartFile file) {
        require(parsing.tryAcquire(),"已有文件正在解析，请稍后重试");
        try {
            var parts=new ArrayList<Piece>();
            if (Objects.toString(file.getOriginalFilename(),"").toLowerCase(Locale.ROOT).endsWith(".pdf")) {
                try (var pdf=Loader.loadPDF(OfficeFiles.read(file,"pdf"))) {
                    require(!pdf.isEncrypted() && pdf.getNumberOfPages()<=100,"请使用未加密且不超过 100 页的 PDF");
                    var reader=new PDFTextStripper();
                    for(int i=1;i<=pdf.getNumberOfPages();i++) {
                        reader.setStartPage(i);
                        reader.setEndPage(i);
                        split(parts,"第 "+i+" 页",reader.getText(pdf));
                    }
                }
            } else {
                try (var word=new XWPFDocument(new ByteArrayInputStream(OfficeFiles.read(file,"docx")))) {
                    int position=0,first=1;
                    StringBuilder block=new StringBuilder();
                    for(var item:word.getBodyElements()) {
                        position++;
                        String text=item instanceof XWPFParagraph p?p.getText():item instanceof XWPFTable t?t.getText():"";
                        if (!text.isBlank()) block.append(text).append('\n');
                        if(block.length()>=500) {
                            split(parts,"第 "+first+"–"+position+" 段",block.toString());
                            first=position+1;
                            block.setLength(0);
                        }
                    }
                    split(parts,"第 "+first+"–"+position+" 段",block.toString());
                }
            }
            require(!parts.isEmpty(),"未识别到文字，扫描件请先进行文字识别");
            return parts;
        } catch (WorkflowException ex) { throw ex; }
        catch (IOException | RuntimeException ex) {throw new WorkflowException("文档无法读取，请核对格式和加密状态");}
        finally { parsing.release(); }
    }

    private void split(List<Piece> parts,String location,String value) {
        String text=value.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]","").strip();
        int start=0,part=0;
        while(start<text.length()) {
            int end=Math.min(text.length(),start+760);
            if (end<text.length()) {
                int stop=Math.max(text.lastIndexOf('。',end-1),text.lastIndexOf('\n',end-1));
                if (stop>start+360) end=stop+1;
                if(Character.isHighSurrogate(text.charAt(end-1))) end--;
            }
            require(parts.size()<160,"制度正文过长，请拆分为多份文件");
            String chunk=text.substring(start,end).strip();
            if(!chunk.isEmpty()) parts.add(new Piece(location+" · 片段 "+(++part),chunk));
            if(end==text.length()) break;
            start=end-48;
            if(Character.isLowSurrogate(text.charAt(start))) start++;
        }
    }
}
