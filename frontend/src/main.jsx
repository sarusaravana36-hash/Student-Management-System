import { useEffect, useState } from 'react'
import { createRoot } from 'react-dom/client'
import { BarChart, Bar, LineChart, Line, XAxis, YAxis, Tooltip, ReferenceLine, ResponsiveContainer } from 'recharts'
import './style.css'

async function api(path, token, body, method) {
  const res = await fetch('/api' + path, {
    method: method || (body ? 'POST' : 'GET'),
    headers: { 'Content-Type': 'application/json', ...(token && { Authorization: 'Bearer ' + token }) },
    body: body && JSON.stringify(body)
  })
  if (!res.ok) throw new Error(res.status === 401 ? 'Login failed or expired. Log in again.' : 'Request failed: ' + res.status)
  const text = await res.text()
  return text ? JSON.parse(text) : null
}

const Chart = ({ data }) => data.length === 0 ? <p>No attendance marked yet.</p> : (
  <ResponsiveContainer width="100%" height={300}>
    <BarChart data={data}>
      <XAxis dataKey="label" /><YAxis domain={[0, 100]} unit="%" /><Tooltip />
      <ReferenceLine y={75} stroke="#b42318" strokeDasharray="4 4" />
      <Bar dataKey="percentage" fill="#1f4e79" />
    </BarChart>
  </ResponsiveContainer>
)

function Fields({ names, onSave, label, initial = {} }) {
  const [v, setV] = useState(initial)
  return <form onSubmit={async e => { e.preventDefault(); if (await onSave(v)) setV(initial) }}>
    {names.map(n => <input key={n} placeholder={n} aria-label={n} type={n === 'password' ? 'password' : 'text'}
      required={['name', 'email', 'password', 'code'].includes(n)} value={v[n] || ''}
      onChange={e => setV({ ...v, [n]: e.target.value })} />)}
    <button>{label}</button>
  </form>
}

const Pick = ({ label, value, items, onChange }) => (
  <select aria-label={label} value={value || ''} onChange={e => onChange(Number(e.target.value))}>
    <option value="" disabled>{label}</option>
    {items.map(i => <option key={i.id || i.enrollmentId} value={i.id || i.enrollmentId}>{i.name}</option>)}
  </select>
)

function useApi(token) {
  const [message, setMessage] = useState('')
  const run = async (path, body, method) => {
    try {
      const data = await api(path, token, body, method)
      if (body || method) setMessage('Saved')
      return data ?? true
    } catch (e) { setMessage(e.message) }
  }
  return [run, <p className="toast" role="status">{message}</p>]
}

function Profile({ token }) {
  const [run, note] = useApi(token)
  const [me, setMe] = useState(null)
  useEffect(() => { run('/me').then(setMe) }, [])
  return me && <><h2>My profile</h2>
    <p>{me.email} {me.rollNo} {me.department}</p>
    <Fields names={['phone']} label="Save phone" initial={{ phone: me.phone }}
      onSave={async v => { await run('/me', v, 'PUT') }} />{note}</>
}

function Admin({ token }) {
  const [run, note] = useApi(token)
  const [users, setUsers] = useState([])
  const [courses, setCourses] = useState([])
  const [members, setMembers] = useState([])
  const [months, setMonths] = useState([])
  const [course, setCourse] = useState()
  const [student, setStudent] = useState()
  const [role, setRole] = useState('STUDENT')
  const [editing, setEditing] = useState(null)
  const load = async () => {
    setUsers(await run('/admin/users') || [])
    setCourses(await run('/courses') || [])
    setMonths(await run('/admin/summary') || [])
    if (course) setMembers(await run(`/courses/${course}/students`) || [])
  }
  useEffect(() => { load() }, [course])
  const change = async (...args) => { const ok = await run(...args); if (ok) load(); return ok }
  const remove = (path, what) => <button onClick={() => window.confirm(`Delete ${what}?`) && change(path, null, 'DELETE')}>Delete</button>
  const staff = users.filter(u => u.role === 'STAFF')
  const details = ['name', 'email', 'rollNo', 'department', 'phone']
  return <>{note}
    <h2>Add student or staff</h2>
    <select aria-label="Role" value={role} onChange={e => setRole(e.target.value)}><option>STUDENT</option><option>STAFF</option></select>
    <Fields names={[...details, 'password']} label="Add" onSave={v => change('/admin/users', { ...v, role })} />
    <h2>People</h2>
    {users.filter(u => u.role !== 'ADMIN').map(u => <div className="row" key={u.id}>
      <span>{u.name} ({u.role.toLowerCase()})</span>
      <button onClick={() => setEditing(u)}>Edit</button>{remove('/admin/users/' + u.id, u.name)}</div>)}
    {editing && <Fields key={editing.id} names={details} label="Save changes" initial={editing}
      onSave={async v => { if (await change('/admin/users/' + editing.id, v, 'PUT')) setEditing(null) }} />}
    <h2>Courses</h2>
    <Fields names={['code', 'name']} label="Add course" onSave={v => change('/admin/courses', v)} />
    {courses.map(c => <div className="row" key={c.id}><span>{c.name}</span>
      <Pick label="Assign staff" value={c.staffId} items={staff} onChange={staffId => change('/admin/courses/' + c.id, { staffId }, 'PUT')} />
      {remove('/admin/courses/' + c.id, c.name)}</div>)}
    <h2>Enrollment</h2>
    <Pick label="Course" value={course} items={courses} onChange={setCourse} />
    <Pick label="Student" value={student} items={users.filter(u => u.role === 'STUDENT')} onChange={setStudent} />
    <button disabled={!course || !student} onClick={() => change('/admin/enrollments', { studentId: student, courseId: course })}>Enroll</button>
    {members.map(m => <div className="row" key={m.enrollmentId}><span>{m.name}</span>{remove('/admin/enrollments/' + m.enrollmentId, 'enrollment of ' + m.name)}</div>)}
    <h2>Monthly attendance</h2>
    <ResponsiveContainer width="100%" height={260}>
      <LineChart data={months}><XAxis dataKey="label" /><YAxis domain={[0, 100]} unit="%" /><Tooltip />
        <Line dataKey="percentage" stroke="#1f4e79" /></LineChart>
    </ResponsiveContainer>
  </>
}

function Staff({ token }) {
  const [run, note] = useApi(token)
  const [courses, setCourses] = useState([])
  const [course, setCourse] = useState()
  const [members, setMembers] = useState([])
  const [data, setData] = useState([])
  const [date, setDate] = useState(new Date().toLocaleDateString('en-CA'))
  const [exam, setExam] = useState('Internal 1')
  const load = async () => setData(await run(`/courses/${course}/summary`) || [])
  useEffect(() => { run('/courses').then(c => setCourses(c || [])) }, [])
  useEffect(() => { if (course) { run(`/courses/${course}/students`).then(m => setMembers(m || [])); load() } }, [course])
  return <>{note}<h2>My courses</h2>
    <Pick label="Choose course" value={course} items={courses} onChange={setCourse} />
    <input type="date" aria-label="Date" value={date} onChange={e => setDate(e.target.value)} />
    <select aria-label="Exam" value={exam} onChange={e => setExam(e.target.value)}>
      <option>Internal 1</option><option>Internal 2</option><option>Final</option></select>
    {members.map(m => <div className="row" key={m.enrollmentId}><span>{m.name}</span>
      {[true, false].map(present => <button key={String(present)} onClick={async () => {
        if (await run('/staff/attendance', { enrollmentId: m.enrollmentId, date, present })) load()
      }}>{present ? 'Present' : 'Absent'}</button>)}
      <Fields names={['score']} label="Save mark" onSave={v => run('/staff/marks', { enrollmentId: m.enrollmentId, exam, score: Number(v.score) })} />
    </div>)}
    {course && <><h2>Attendance</h2><Chart data={data} /></>}
  </>
}

function Student({ token }) {
  const [run, note] = useApi(token)
  const [rows, setRows] = useState([])
  useEffect(() => { run('/student/report').then(r => setRows(r || [])) }, [])
  return <>{note}<h2>My courses</h2>
    {rows.map(r => <p key={r.course}><b>{r.course}</b>: {r.classes ? r.attendance + '% attendance' : 'no classes marked'}. {r.marks.join(', ')}</p>)}
    <Chart data={rows.filter(r => r.classes).map(r => ({ label: r.course, percentage: r.attendance }))} />
  </>
}

function ChangePassword({ token }) {
  const [run, note] = useApi(token)
  const empty = { currentPassword: '', newPassword: '' }
  const [form, setForm] = useState(empty)
  const labels = { currentPassword: 'Current password', newPassword: 'New password (min 8)' }

  const save = async e => {
    e.preventDefault()
    if (await run('/me/password', form, 'PUT')) setForm(empty)
  }

  return <>
    <h2>Change password</h2>
    <form onSubmit={save}>
      {Object.keys(labels).map(k => <input key={k} type="password" required
        minLength={k === 'newPassword' ? 8 : undefined}
        placeholder={labels[k]} aria-label={labels[k]} value={form[k]}
        onChange={e => setForm({ ...form, [k]: e.target.value })} />)}
      <button>Update password</button>
    </form>
    {note}
  </>
}

function App() {
  const [user, setUser] = useState(null)
  const [type, setType] = useState('STUDENT')
  const [form, setForm] = useState({ email: '', password: '' })
  const [error, setError] = useState('')
  const names = { STUDENT: 'Student', STAFF: 'Staff', ADMIN: 'Admin' }

  const choose = role => {
    setType(role)
    setForm({ email: '', password: '' })
    setError('')
  }

  const login = async e => {
    e.preventDefault()
    try {
      const u = await api('/login', null, form)
      if (u.role !== type) return setError(`This is not a ${names[type].toLowerCase()} account.`)
      setUser(u)
      setError('')
    } catch (err) { setError(err.message) }
  }

  return <>
    <header>
      <h1>Student Management System</h1>
      <p>Attendance, marks and courses in one place</p>
    </header>
    {!user ? <main className="card login">
      <nav>{Object.keys(names).map(role => <button key={role} aria-pressed={type === role}
        onClick={() => choose(role)}>{names[role]}</button>)}</nav>
      <h2>{names[type]} Login</h2>
      <form onSubmit={login}>
        {['email', 'password'].map(k => <input key={k} type={k} placeholder={k} aria-label={k} required
          value={form[k]} onChange={e => setForm({ ...form, [k]: e.target.value })} />)}
        <button className="primary">Log in</button>
      </form>
      <p role="alert">{error}</p>
    </main> : <main className="card">
      <div className="topbar">
        <strong>Welcome, {user.name}</strong>
        <button onClick={() => { setUser(null); choose(user.role) }}>Log out</button>
      </div>
      {{ ADMIN: <Admin token={user.token} />, STAFF: <Staff token={user.token} />, STUDENT: <Student token={user.token} /> }[user.role]}
      <Profile token={user.token} />
      <ChangePassword token={user.token} />
    </main>}
  </>
}

createRoot(document.getElementById('root')).render(<App />)