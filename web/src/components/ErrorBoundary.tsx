import { Component, type ErrorInfo, type ReactNode } from 'react'

type Props = { children: ReactNode }
type State = { error: Error | null }

export class ErrorBoundary extends Component<Props, State> {
  state: State = { error: null }

  static getDerivedStateFromError(error: Error): State {
    return { error }
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    console.error('[OliveSmart] rendu interrompu', error, info.componentStack)
  }

  private reset = () => {
    this.setState({ error: null })
    window.location.assign('/')
  }

  render() {
    const { error } = this.state
    if (!error) return this.props.children

    return (
      <main className="mx-auto max-w-xl px-6 py-16">
        <div className="rounded-lg border border-red-200 bg-red-50 p-6">
          <h1 className="text-lg font-semibold text-red-800">Une erreur d'affichage est survenue</h1>
          <p className="mt-2 text-sm text-red-700">
            La page n'a pas pu etre rendue. Vos donnees sont intactes ; rechargez le tableau de bord pour
            reprendre.
          </p>
          <pre className="mt-4 max-h-40 overflow-auto rounded bg-white/70 p-3 text-xs text-red-900">
            {error.message}
          </pre>
          <button
            type="button"
            onClick={this.reset}
            className="mt-4 rounded bg-olive-600 px-4 py-2 text-sm font-medium text-white hover:bg-olive-700"
          >
            Revenir au tableau de bord
          </button>
        </div>
      </main>
    )
  }
}
