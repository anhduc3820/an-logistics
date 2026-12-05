import { vi } from '../vi.js';

interface InstallGuideScreenProps {
  iosBlocked: boolean;
  onContinue: () => void;
}

export function InstallGuideScreen({ iosBlocked, onContinue }: InstallGuideScreenProps) {
  return (
    <div className="driver-shell">
      <header className="driver-header">
        <h1>{vi.appName}</h1>
      </header>

      <main className="driver-main">
        <section className="card">
          <h2>{vi.install.title}</h2>
          <p>{vi.install.subtitle}</p>
          {iosBlocked && (
            <div className="error-box" role="alert">
              {vi.install.iosBlockedNotice}
            </div>
          )}
        </section>

        <section className="card">
          <h2>{vi.install.iosTitle}</h2>
          <ol>
            {vi.install.iosSteps.map((step) => (
              <li key={step}>{step}</li>
            ))}
          </ol>
        </section>

        <section className="card">
          <h2>{vi.install.androidTitle}</h2>
          <ol>
            {vi.install.androidSteps.map((step) => (
              <li key={step}>{step}</li>
            ))}
          </ol>
        </section>
      </main>

      {!iosBlocked && (
        <div className="sticky-bottom">
          <button type="button" className="btn-primary" onClick={onContinue}>
            {vi.install.continueToLogin}
          </button>
        </div>
      )}
    </div>
  );
}
