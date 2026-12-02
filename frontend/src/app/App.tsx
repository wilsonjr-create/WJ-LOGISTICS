import { BrandMark } from '../shared/components/BrandMark';
import { Panel } from '../shared/components/Panel';

export function App() {
  return (
    <main className="flex min-h-screen items-center justify-center px-6">
      <Panel labelledBy="application-title" className="w-full max-w-xl p-10">
        <BrandMark className="mb-8" />

        <p className="mb-3 text-xs font-medium tracking-widest text-wj-steel">
          INTELLIGENT TRANSPORT SOLUTIONS
        </p>

        <h1 id="application-title" className="text-4xl font-semibold tracking-tight text-wj-text">
          WJ Logistics
        </h1>

        <p className="mt-4 leading-relaxed text-wj-muted">Frontend engineering foundation.</p>

        <div role="status" className="mt-8 border-t border-wj-border pt-5 text-sm text-wj-steel">
          Application foundation initialized.
        </div>
      </Panel>
    </main>
  );
}
