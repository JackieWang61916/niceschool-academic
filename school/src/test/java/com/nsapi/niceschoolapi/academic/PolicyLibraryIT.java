package com.nsapi.niceschoolapi.academic;

import com.nsapi.niceschoolapi.common.exception.WorkflowException;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.util.*;
import static org.junit.Assert.*;

public class PolicyLibraryIT extends AcademicFixture {
    @Autowired PolicyReader reader;
    @Autowired PolicyLibrary library;
    @Autowired Advisor advisor;
    @Autowired CreditLedger ledger;

    @Test public void importDocumentsVersionAndScopeRetrievalBeforeRanking() throws Exception {
        var bytes=new ByteArrayOutputStream();
        try(var doc=new XWPFDocument()) {
            doc.createParagraph().createRun().setText("实习归档材料需本人签字，并提交学院教学秘书。");
            doc.createTable(1,1).getRow(0).getCell(0).setText("实践考核回执");
            doc.write(bytes);
        }
        var chunks=reader.read(new MockMultipartFile("file","policy.docx","application/octet-stream",bytes.toByteArray()));
        assertTrue(chunks.get(0).content().contains("实践考核回执"));
        var v1=new PolicyLibrary.Edit(0,0,"实习归档","实践处","实习归档 实践考核","teacher");
        int id=library.publish("R",v1,chunks);
        String first=advisor.answer("T1","teacher","实习归档").sources().get(0).origin();
        assertTrue(first.contains("实践处") && first.contains("第 1 版"));
        assertTrue(advisor.answer("S1","student","实习归档").sources().stream().noneMatch(x->x.origin().contains("实践处")));
        var second=new PolicyLibrary.Edit(id,2,"实习归档","实践处","实习归档 实践考核","all");
        library.publish("R",second,List.of(new PolicyReader.Piece("第 1 页","新版规则包含实验日志")));
        assertTrue(advisor.answer("S1","student","实习归档").message().contains("实验日志"));
        assertEquals(2,library.list().size());
        library.activate(new PolicyLibrary.Activate(id,3,1,true));
        assertTrue(advisor.answer("S1","student","实习归档").sources().stream().noneMatch(x->x.origin().contains("实践处")));
        library.activate(new PolicyLibrary.Activate(id,4,1,false));
        assertTrue(advisor.answer("T1","teacher","实习归档").sources().stream().noneMatch(x->x.origin().contains("实践处")));
        assertThrows(WorkflowException.class,()->library.activate(new PolicyLibrary.Activate(id,3,2,true)));
    }

    @Test public void pdfReportsPageAndRejectsMalformedOrEmptyImports() throws Exception {
        var bytes=new ByteArrayOutputStream();
        try(var document=new PDDocument()) {
            document.addPage(new PDPage());
            var page=new PDPage();
            document.addPage(page);
            try(var stream=new PDPageContentStream(document,page)) {
                stream.beginText();
                stream.newLineAtOffset(30,650);
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA),12);
                stream.showText("Academic tutorial: practice credits");
                stream.endText();
            }
            document.save(bytes);
        }
        var pieces=reader.read(new MockMultipartFile("file","test.pdf","application/pdf",bytes.toByteArray()));
        assertEquals(1,pieces.size());
        assertTrue(pieces.get(0).locator().contains("第 2 页"));
        assertTrue(pieces.get(0).content().contains("practice credits"));
        assertThrows(WorkflowException.class,()->reader.read(new MockMultipartFile("file","a.docx","application/pdf",bytes.toByteArray())));
        assertThrows(WorkflowException.class,()->reader.read(new MockMultipartFile("file","a.pdf","application/pdf",new byte[0])));
    }

    @Test public void roleSpecificActionsNeverPublishOrAlterAcademicData() {
        int tcid=publish(task(1,1,1,3,0,1),1,2,"A101");
        assertEquals("/home/planner",advisor.answer("S1","student","生成一个选课方案").path());
        assertEquals("已选择",enrollment.enroll("S1",1,tcid));
        db.update("""
                insert into stu_exam(sid,scid,normalexam,testexam,sumexam,stime,studynature)
                select sid,scid,70,70,70,1,0 from stu_course
                """);
        var before=ledger.progress(1);
        var trial=advisor.answer("S1","student","课程1考 85 分的绩点");
        assertTrue(trial.lines().stream().anyMatch(v->v.contains("预计绩点")));
        assertEquals(before,ledger.progress(1));
        assertEquals("/home/workflows?kind=GRADE",advisor.answer("S1","student","帮我申请成绩复查").path());
        assertEquals(0,db.queryForObject("select count(*) from wf_case",Integer.class).intValue());
        assertEquals("/home/operations",advisor.answer("admin","admin","哪些课需要扩班").path());
        assertEquals("/home/insights",advisor.answer("T1","teacher","成绩分析").path());
        assertNotEquals("/home/operations",advisor.answer("S1","student","哪些课需要扩班").path());
    }
}
