export interface Answer {
  title:string; message:string; lines:string[]; mode:'LIVE'|'GUIDE'|'LOCAL_MODEL'; path?:string
  sources:{ title:string;origin:string;path?:string;excerpt:string }[]
}
export const starter:Record<string,string[]> = {
  student:['我还差多少学分？','这周有哪些课？','推荐选什么课？','我的考试安排','满员后如何加入候补？','转专业流程','生成选课方案，避开早八','可用哪些替代课程？','帮我申请成绩复查'],
  teacher:['本周授课安排','我的监考安排','录入成绩时如何保存草稿？','成绩录错了如何更正？','我的审批职责','我的教学班成绩分析'],
  admin:['今天有多少待办？','自动排课无解怎么办？','如何开放选课轮次？','如何发布培养方案？','毕业预审流程','哪些课程有扩班需求？'],
}
export interface Article {
  id:number;title:string;keywords:string;body:string;source:string;audience:string;enabled:number;created:string
}
export const audiences:Record<string,string>={ all:'全校',student:'学生',teacher:'教师',admin:'管理员' }
export const labels={ LIVE:'实时查询', GUIDE:'知识检索', LOCAL_MODEL:'本地模型摘要' }
