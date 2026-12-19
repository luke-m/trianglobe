import { Game } from '../game/Game'
import { NewPlayerLink } from '../game/NewPlayerLink'

export default function HomePage() {
  return (
    // Exactly the window's height, never a page scrollbar: the wheel over the globe
    // always zooms the globe (spec 005 AC 8a).
    <main className="flex h-dvh flex-col items-center gap-4 overflow-hidden bg-slate-950 py-6 text-slate-100">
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
