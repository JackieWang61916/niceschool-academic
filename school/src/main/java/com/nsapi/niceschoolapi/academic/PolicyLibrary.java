package com.nsapi.niceschoolapi.academic;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

@Service
public class PolicyLibrary {
    public record Edit(int document,int revision,String title,String origin,String keywords,String audience) {}
    public record Activate(int document,int revision,int version,boolean enabled) {}
    private final JdbcTemplate db;
    private final Academics data;
    public PolicyLibrary(JdbcTemplate db,Academics data) { this.db=db; this.data=data; }

    public List<Map<String,Object>> list() {
        return db.queryForList("""
                select d.id,d.title,d.current_version activeVersion,d.revision,d.enabled,v.audience,v.keywords,v.version,
                  v.origin_name origin,v.created_by author,v.created_at created,
                  (select count(*) from policy_piece p where p.document_id=d.id and p.version=v.version) pieces
                from policy_document d join policy_version v on d.id=v.document_id
                order by d.id desc,v.version desc
                """);
    }

    public List<PolicyReader.Piece> read(int id,int version) {
        return db.query("select locator,content from policy_piece where document_id=? and version=? order by sequence_no",
                (r,i)->new PolicyReader.Piece(r.getString(1),r.getString(2)),id,version);
    }

    String generation() {
        return db.queryForObject("select stamp from policy_generation where id=1",String.class);
    }

    void modified() {
        db.update("update policy_generation set stamp=? where id=1",UUID.randomUUID().toString());
    }

    private void checkCapacity() {
        require(db.queryForObject("""
                select count(*) from policy_document d join policy_piece p on p.document_id=d.id and p.version=d.current_version
                where d.enabled=1
                """,Long.class)<=500,"启用文档超过 500 个检索片段，请先停用旧资料");
    }

    @Transactional
    public int publish(String actor,Edit edit,List<PolicyReader.Piece> parts) {
        require(edit.audience!=null && Set.of("student","teacher","admin","all").contains(edit.audience),"请指定可见范围");
        require(!parts.isEmpty() && parts.size()<=160,"文档片段数量无效");
        modified();
        int id=edit.document;
        String title=Academics.text(edit.title,100,"标题");
        if (id==0) id=data.create("insert into policy_document(title) values(?)",title);
        else require(db.queryForObject("select count(*) from policy_document where id=? and revision=? and title=?",
                Integer.class,id,edit.revision,title)==1,"文档不存在或版本已变化");
        int version=db.queryForObject("select coalesce(max(version),0)+1 from policy_version where document_id=?",Integer.class,id);
        db.update("insert into policy_version(document_id,version,origin_name,audience,keywords,created_by) values(?,?,?,?,?,?)",
                id,version,Academics.text(edit.origin,120,"发布来源"),edit.audience,Academics.text(edit.keywords,160,"检索词"),actor);
        List<Object[]> values=new ArrayList<>();
        for (var p:parts) values.add(new Object[]{id,version,values.size()+1,p.locator(),p.content()});
        db.batchUpdate("insert into policy_piece(document_id,version,sequence_no,locator,content) values(?,?,?,?,?)",values);
        db.update("update policy_document set current_version=?,enabled=1,revision=revision+1 where id=?",version,id);
        checkCapacity();
        return id;
    }

    @Transactional
    public void activate(Activate input) {
        modified();
        require(db.update("""
                update policy_document d set enabled=?,current_version=?,revision=revision+1
                where d.id=? and d.revision=? and exists(select 1 from policy_version v where v.document_id=d.id and v.version=?)
                """,input.enabled?1:0,input.version,input.document,input.revision,input.version)==1,"版本已变化，请刷新");
        checkCapacity();
    }

    List<KnowledgeIndex.Guide> documents(String role) {
        return db.query("""
                select d.id,d.title,v.keywords,p.content,v.origin_name,v.version,p.locator,p.sequence_no
                from policy_document d join policy_version v on v.document_id=d.id and v.version=d.current_version
                join policy_piece p on p.document_id=d.id and p.version=v.version
                where d.enabled=1 and v.audience in ('all',?) order by d.id desc,p.sequence_no
                """,(r,i)->new KnowledgeIndex.Guide("doc-"+r.getInt(1)+"-"+r.getInt(8),role,r.getString(2),r.getString(3),
                r.getString(4),null,r.getString(5)+" · 第 "+r.getInt(6)+" 版 · "+r.getString(7)),role);
    }
}
