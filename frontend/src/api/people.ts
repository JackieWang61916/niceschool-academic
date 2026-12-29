import { get, list, postForm, type Fields } from './http'
import { dateText } from '../format'

export interface Student {
  sid: number; stuid: string; sname: string; sgender: string; stustate: number
  classid: number; classname: string; scardid: string; sphone: string; snation: string
  sbirthday: string; pid: number; saddress: string; entertime: string; leavetime?: string; drreason?: string
}
export interface Teacher {
  tid: number; tchid: string; tname: string; tgender: string; tchstate: number
  tcardid: string; tphone: string; tnation: string; tbirthday: string; pid: number
  taddress: string; entertime: string
}
export interface Person {
  id?: number; login?: string; name: string; gender: string; card: string; phone: string; nation: string
  address: string; birthday: string; entry: string; pid?: number; state: number; classid?: number
}
export const studentStates = ['注册学籍', '保留学籍', '已离校', '已毕业']
export const teacherStates = ['在职', '离职', '休假']
export const politics = () => get<{pid: number; pname: string}[]>('/api/people/politics')
export const directory = (teachers: boolean, withdrawn: boolean, filters: Fields) =>
  list<Student | Teacher>(teachers ? '/selTeacher' : withdrawn ? '/selDropout' : '/selStudent', filters)

export async function person(teacher: boolean, id: number): Promise<Person> {
  if (teacher) {
    const row = await get<Teacher>('/api/people/teacher', { id })
    return {
      id: row.tid, login: row.tchid, name: row.tname, gender: row.tgender,
      card: row.tcardid, phone: row.tphone, nation: row.tnation, address: row.taddress,
      birthday: dateText(row.tbirthday), entry: dateText(row.entertime), pid: row.pid, state: row.tchstate,
    }
  }
  const row = await get<Student>('/api/people/student', { id })
  return {
    id: row.sid, login: row.stuid, name: row.sname, gender: row.sgender, card: row.scardid,
    phone: row.sphone, nation: row.snation, address: row.saddress, birthday: dateText(row.sbirthday),
    entry: dateText(row.entertime), pid: row.pid, state: row.stustate, classid: row.classid,
  }
}

export function identity(card: string) {
  const match = /^[1-9]\d{5}((?:18|19|2\d)\d{2})(0[1-9]|1[0-2])(0[1-9]|[12]\d|3[01])\d{2}(\d)[\dXx]$/.exec(card)
  if (!match || new Date(+match[1], +match[2] - 1, +match[3]).getDate() !== +match[3]) return null
  return { birthday: match.slice(1, 4).join('-'), gender: +match[4] % 2 ? '男' : '女' }
}

export async function savePerson(teacher: boolean, row: Person, initialPassword?: string, expectedTerm?: number) {
  const prefix = teacher ? 't' : 's'
  const payload = {
    pid: row.pid, birthday: row.birthday,
    [prefix + 'name']: row.name, [prefix + 'gender']: row.gender, [prefix + 'cardid']: row.card,
    [prefix + 'nation']: row.nation, [prefix + 'phone']: row.phone, [prefix + 'address']: row.address,
    classid: teacher ? undefined : row.classid,
  }
  if (!row.id) {
    const result = await postForm(teacher ? '/addTeacher' : '/addStudent', { ...payload, tertime: row.entry, initialPassword })
    if (!result.success || !result.message) throw new Error('未收到建档确认，请先核对名单')
    return result.message
  }
  const result = await postForm<{ msg: string }>(teacher ? '/updateTeacher' : '/updateStudent', {
    ...payload, expectedTerm, [prefix + 'id']: row.id, [teacher ? 'tchstate' : 'stustate']: row.state,
  })
  if (result.msg !== '修改成功！') throw new Error(result.msg || '修改失败，请核对资料')
  return result.msg
}
export const teacherImpact = (tid:number) =>
  get<{termId:number;termName:string;sections:number;students:number;drafts:number}>('/api/enrollments/teacher-impact',{tid})

export async function withdraw(stuid: string, drreason: string, expectedTerm?: number) {
  const result = await postForm<{msg: string}>('/delStudent', { stuid, drreason, expectedTerm })
  if (result.msg !== '操作成功') throw new Error(result.msg || '退学未生效，请先核对名单')
}

export const nations = '汉族 蒙古族 回族 藏族 维吾尔族 苗族 彝族 壮族 布依族 朝鲜族 满族 侗族 瑶族 白族 土家族 哈尼族 哈萨克族 傣族 黎族 傈僳族 佤族 畲族 高山族 拉祜族 水族 东乡族 纳西族 景颇族 柯尔克孜族 土族 达斡尔族 仫佬族 羌族 布朗族 撒拉族 毛南族 仡佬族 锡伯族 阿昌族 普米族 塔吉克族 怒族 乌孜别克族 俄罗斯族 鄂温克族 德昂族 保安族 裕固族 京族 塔塔尔族 独龙族 鄂伦春族 赫哲族 门巴族 珞巴族 基诺族'.split(' ')
