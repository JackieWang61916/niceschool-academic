package com.nsapi.niceschoolapi.academic;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.text.Normalizer;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static com.nsapi.niceschoolapi.common.exception.WorkflowException.require;

/** Sparse TF-IDF retrieval. Separate indices ensure hidden policies never affect a user's search results. */
@Service
public class KnowledgeIndex {
    public record Guide(String id,String access,String title,String keywords,String text,String path,String origin) {}
    public record Article(String title,String keywords,String body,String source,String audience) {}
    public record Switch(int id,boolean enabled) {}
    public record Hit(Guide guide,double relevance) {}
    private record Document(Guide guide,Map<String,Double> vector) {}
    private record Index(List<Document> docs,Map<String,Double> idf) {}
    private final Map<String,Index> builtIn=new ConcurrentHashMap<>();
    private final List<Guide> manuals;
    private final JdbcTemplate db;

    public KnowledgeIndex(JdbcTemplate db,ObjectMapper mapper) throws IOException {
        this.db=db;
        try (var stream=new ClassPathResource("academic/guides.json").getInputStream()) {
            manuals=mapper.readValue(stream,new TypeReference<>() {});
        }
    }

    public List<Map<String,Object>> list() {
        return db.queryForList("""
            select article_id as id,title,keywords,body,origin_name as source,audience,enabled,created_at as created
            from policy_article order by article_id desc limit 300
            """);
    }

    @Transactional
    public void publish(Article article,String actor) {
        require(article.audience()!=null && Set.of("student","teacher","admin","all").contains(article.audience()),
                "请选择可见范围");
        require(db.queryForObject("select count(*) from policy_article where enabled=1",Integer.class)<200,
                "已发布条目达到 200 条，请先停用旧条目");
        db.update("insert into policy_article(title,keywords,body,origin_name,audience,created_by) values(?,?,?,?,?,?)",
                Academics.text(article.title(),100,"标题"),Academics.text(article.keywords(),160,"检索词"),
                Academics.text(article.body(),2000,"制度内容"),Academics.text(article.source(),120,"来源"),
                article.audience(),actor);
    }

    public void toggle(Switch change) {
        require(db.update("update policy_article set enabled=? where article_id=?",change.enabled()?1:0,change.id())==1,
                "知识条目不存在");
    }

    public List<Hit> search(String role,String question) {
        List<Guide> extras=db.query("""
                select article_id,title,keywords,body,origin_name from policy_article
                where enabled=1 and audience in ('all',?) order by article_id desc
                """,(r,i)->new Guide("rule-"+r.getInt(1),role,r.getString(2),r.getString(3),r.getString(4),
                null,r.getString(5)),role);
        Index index=extras.isEmpty()?builtIn.computeIfAbsent(role,r->build(r,List.of())):build(role,extras);
        Map<String,Double> query=vector(tokens(question),index.idf());
        return index.docs().stream().map(doc->{
            double score=query.entrySet().stream().mapToDouble(e->e.getValue()*doc.vector().getOrDefault(e.getKey(),0d)).sum();
            if (question.contains(doc.guide().title())) score+=0.5;
            return new Hit(doc.guide(),score);
        }).filter(h->h.relevance()>=0.105).sorted(Comparator.comparingDouble(Hit::relevance).reversed()).limit(3).toList();
    }

    private Index build(String role,List<Guide> extras) {
        List<Guide> texts=new ArrayList<>(extras);
        for (var entry:manuals) if (Arrays.asList(entry.access().split("\\|")).contains(role)) texts.add(entry);
        Map<String,Double> df=new HashMap<>();
        List<Map<String,Double>> parts=new ArrayList<>();
        for (Guide doc:texts) {
            Map<String,Double> tf=tokens(doc.title()+" "+doc.keywords());
            tokens(doc.title()).forEach((word,n)->tf.merge(word,n*2,Double::sum));
            tokens(doc.text()).forEach((word,n)->tf.merge(word,n*0.18,Double::sum));
            parts.add(tf);
            tf.keySet().forEach(word->df.merge(word,1d,Double::sum));
        }
        df.replaceAll((word,freq)->Math.log((1+texts.size())/(freq+1))+1);
        List<Document> weighted=new ArrayList<>();
        for (int i=0;i<texts.size();i++) weighted.add(new Document(texts.get(i),vector(parts.get(i),df)));
        return new Index(List.copyOf(weighted),df);
    }

    private static Map<String,Double> tokens(String input) {
        Map<String,Double> result=new HashMap<>();
        String normalized=Normalizer.normalize(input,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replace("怎么"," ").replace("如何"," ").replace("请问"," ");
        for (String part:normalized.split("[^\\p{IsHan}a-z0-9]+")) {
            for (int length=1;length<=3;length++) for (int i=0;i+length<=part.length();i++) {
                String word=part.substring(i,i+length);
                if (length==1 && "的了么是我吗有要想请与这".contains(word)) continue;
                result.merge(word,length==1?0.24d:1d,Double::sum);
            }
        }
        return result;
    }

    private static Map<String,Double> vector(Map<String,Double> values,Map<String,Double> idf) {
        Map<String,Double> result=new HashMap<>();
        values.forEach((word,n)->{
            if (idf.containsKey(word)) result.put(word,Math.log1p(n)*idf.get(word));
        });
        double norm=Math.sqrt(result.values().stream().mapToDouble(x->x*x).sum());
        if (norm>0) result.replaceAll((word,n)->n/norm);
        return result;
    }
}
