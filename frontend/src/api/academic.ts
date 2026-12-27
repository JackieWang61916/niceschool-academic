import { allOptions, list, postBoolean, type Fields } from './http'

export interface TeacherOption { tid: number; tchid: string; tname: string }
export interface CourseOption { cid: number; cname: string }
export interface WeekOption { wid: number; wname: string; walias?: string }
export interface ScheduleOption { schid: number; schname: string; timeinterval: string; summer: string; winter: string }
export interface TeachingAssignment {
  room?: string; openToAll: boolean; cid: number; wid: number; schid: number; classid: number
  tcid: number; tcsid: number; tid: number; tchid: string; tname: string; classname: string
  cname: string; gname: string; dname: string; wname: string; schname: string
}

const base = '/tchcoursemanage/'
export const getTeachersForSchedule = (params: Fields) => list<TeacherOption>(base + 'findalltch', params)
export const getCoursesForSchedule = (did: number) =>
  allOptions<CourseOption>(base + 'findallcoursebydepartmentname', { did })
export const getWeeks = () => allOptions<WeekOption>(base + 'findallweeks')
export const getSchedules = () => allOptions<ScheduleOption>(base + 'findallschedule')
export const getTeachingAssignments = (tid: number, params: Fields) =>
  list<TeachingAssignment>(base + 'findcoursebytch', { ...params, tid })
export const assignTeaching = (values: Fields) =>
  postBoolean(base + 'addonetchcourse', values, '保存失败，请核对班级、教师的上课时间及课程是否重复。')
export const removeTeaching = (tcsid: number) =>
  postBoolean(base + 'deltchcourse', { tcsid }, '已有学生选课或安排已变化，请先核对选课记录。')
