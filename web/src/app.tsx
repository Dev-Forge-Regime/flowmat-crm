import { focusManager, QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { createBrowserRouter, Link, Navigate, NavLink, Outlet, RouterProvider, useParams, useSearchParams } from 'react-router-dom'
import { ApiError } from './api/http'
import { useProjects, useSettings } from './api/queries'
import { session } from './api/session'
import { Board } from './ui/Board'
import { Failure, Loading } from './ui/common'
import { Contacts } from './ui/Contacts'
import { CustomerPage } from './ui/CustomerPage'
import { Customers } from './ui/Customers'
import { DealList } from './ui/DealList'
import { DealPage } from './ui/DealPage'
import { ForecastPage } from './ui/Forecast'
import { SearchBox, SearchPage } from './ui/Search'
import { useDueCount } from './ui/dueCount'
import { applyTheme, savedTheme, type Theme } from './ui/theme'
import { Today } from './ui/Today'
import { Waiting } from './ui/Waiting'
import { Week } from './ui/Week'

// Coming back from another window counts as well as from another tab; on its own the library hears only the tab.
focusManager.setEventListener((heard) => {
  const back = () => heard()
  window.addEventListener('visibilitychange', back)
  window.addEventListener('focus', back)
  return () => {
    window.removeEventListener('visibilitychange', back)
    window.removeEventListener('focus', back)
  }
})

const client = new QueryClient({
  defaultOptions: {
    // Only an answer that never came is asked for again by itself. A service that answered has waited for FlowMat already.
    queries: { staleTime: 10_000, retry: (count, error) => count < 2 && !(error instanceof ApiError && error.status > 0) },
  },
})

const router = createBrowserRouter([
  { path: '/', element: <Gate />, children: [
    { index: true, element: <Projects /> },
    { path: 'p/:projectId', element: <ProjectFrame />, children: [
      { index: true, element: <Navigate to="board" replace /> },
      { path: 'board', element: <Board /> },
      { path: 'deals', element: <DealList /> },
      { path: 'deals/:dealId', element: <DealPage /> },
      { path: 'waiting', element: <Waiting /> },
      { path: 'forecast', element: <ForecastPage /> },
      { path: 'contacts', element: <Contacts /> },
      { path: 'customers', element: <Customers /> },
      { path: 'partners/:partnerId', element: <CustomerPage /> },
      { path: 'today', element: <Today /> },
      { path: 'today/week', element: <Week /> },
      { path: 'search', element: <SearchPage /> },
    ] },
    { path: '*', element: <main className="page"><h1>없는 화면입니다</h1><Link to="/">처음으로</Link></main> },
  ] },
], { basename: import.meta.env.BASE_URL })

export function App() {
  return <QueryClientProvider client={client}><RouterProvider router={router} /></QueryClientProvider>
}

/** Nothing is shown before someone is signed in; where to sign in is the session source's to say. */
function Gate() {
  const signedIn = useQuery({ queryKey: ['session'], queryFn: () => session.renew(), staleTime: Infinity, retry: 1, refetchOnWindowFocus: false })
  if (signedIn.isPending) return <main className="page"><Loading what="로그인 정보" /></main>
  if (signedIn.isError) return <main className="page"><h1>영업 관리</h1><Failure error={signedIn.error} retry={() => signedIn.refetch()} /></main>
  if (!signedIn.data) {
    return <main className="page narrow">
      <h1>영업 관리</h1>
      <p>FlowMat 계정으로 씁니다. FlowMat에서 로그인한 뒤 이 화면으로 돌아오세요.</p>
      <p className="row"><a className="button primary" href={session.signInUrl()}>FlowMat에서 로그인</a>
        <button type="button" onClick={() => signedIn.refetch()}>로그인했습니다</button></p>
    </main>
  }
  return <Outlet />
}

function Header({ children }: { children?: React.ReactNode }) {
  const [theme, setTheme] = useState<Theme>(savedTheme)
  return <header className="top">
    <a className="skip" href="#main">본문으로</a>
    {children}
    <label className="theme"><span className="hidden">화면 밝기</span>
      <select value={theme} onChange={(event) => { const next = event.target.value as Theme; applyTheme(next); setTheme(next) }}>
        <option value="system">기기 설정</option><option value="light">밝게</option><option value="dark">어둡게</option>
      </select></label>
    <button type="button" className="quiet" onClick={() => session.signOut().then(() => { client.clear(); window.location.assign(import.meta.env.BASE_URL) })}>로그아웃</button>
  </header>
}

function Projects() {
  const projects = useProjects()
  return <><Header><strong className="brand">영업 관리</strong></Header>
    <main id="main" className="page narrow">
      <h1>프로젝트</h1>
      {projects.isPending ? <Loading what="프로젝트" /> : projects.isError ? <Failure error={projects.error} retry={() => projects.refetch()} />
        : projects.data.length === 0 ? <p>아직 프로젝트가 없습니다. FlowMat에서 프로젝트를 만들면 여기에 보입니다.</p>
          : <ul className="plain list">{projects.data.map((one) => <li key={one.projectId}>
            <Link className="block" to={`/p/${encodeURIComponent(one.projectId)}/board`}>{one.projectName}</Link></li>)}</ul>}
    </main></>
}

function ProjectFrame() {
  const { projectId = '' } = useParams()
  const local = useSettings().data?.master === 'local'
  // The box starts again with what the address looks for, and empty once the search is left.
  const find = useSearchParams()[0].get('find') ?? ''
  const name = useProjects().data?.find((one) => one.projectId === projectId)?.projectName
  const waiting = useDueCount(projectId, name ? `${name} · 영업 관리` : '영업 관리')
  return <><Header>
    <Link className="brand" to="/">{name ?? '영업 관리'}</Link>
    <nav aria-label="화면"><NavLink to="today">오늘 할 일{waiting > 0 && <> <span className="badge" aria-hidden="true">{waiting}</span><span className="hidden">{waiting}건 남음</span></>}</NavLink><NavLink to="board">영업 단계</NavLink><NavLink to="forecast">예측</NavLink><NavLink to="contacts">담당자</NavLink>
      {local && <NavLink to="customers">고객</NavLink>}</nav>
    <SearchBox key={find} projectId={projectId} />
  </Header><Outlet key={projectId} /></>
}
