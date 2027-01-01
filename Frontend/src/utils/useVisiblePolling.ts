import { useEffect, useEffectEvent, useRef } from 'react'

export function useVisiblePolling(
  load: (signal: AbortSignal) => Promise<void>,
  { queryKey, enabled = true, delay = 0 }: { queryKey: string; enabled?: boolean; delay?: number },
) {
  const run = useEffectEvent(load)
  const refresh = useRef<() => void>(() => {})

  useEffect(() => {
    let disposed = false
    let pending = false
    let current: AbortController | undefined
    let timer: number | undefined
    let initial: number | undefined

    async function refreshNow() {
      if (disposed || document.hidden) return
      if (current) {
        if (current.signal.aborted) pending = true
        return
      }
      const controller = new AbortController()
      current = controller
      try {
        await run(controller.signal)
      } finally {
        current = undefined
        if (pending) {
          pending = false
          void refreshNow()
        }
      }
    }

    function syncVisibility() {
      window.clearInterval(timer)
      window.clearTimeout(initial)
      if (document.hidden) {
        pending = false
        current?.abort()
        return
      }
      initial = window.setTimeout(() => { void refreshNow() }, delay)
      if (enabled) timer = window.setInterval(() => { void refreshNow() }, 30_000)
    }

    refresh.current = () => { void refreshNow() }
    document.addEventListener('visibilitychange', syncVisibility)
    syncVisibility()
    return () => {
      disposed = true
      current?.abort()
      window.clearInterval(timer)
      window.clearTimeout(initial)
      document.removeEventListener('visibilitychange', syncVisibility)
      refresh.current = () => {}
    }
  }, [queryKey, enabled, delay])

  return () => refresh.current()
}
