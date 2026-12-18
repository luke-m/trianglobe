import { Game } from '../game/Game'
import { NewPlayerLink } from '../game/NewPlayerLink'

export default function HomePage() {
  return (
    <main className="flex min-h-screen flex-col items-center gap-4 bg-slate-950 py-6 text-slate-100">
      <header className="relative w-full px-4 text-center">
        <h1 className="text-3xl font-bold tracking-tight sm:text-4xl">Trianglobe</h1>
        <p className="text-sm text-slate-400">Find the five. Solve the sphere.</p>
        <div className="absolute top-0 right-4">
          <NewPlayerLink />
        </div>
      </header>
      <Game />
    </main>
  )
}
