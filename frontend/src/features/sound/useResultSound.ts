import { useContext, useEffect } from 'react'
import { PreferencesContext } from '../preferences/preferencesContext'
import { playResultSound } from './resultSound'

/** Plays the result sound once for each newly shown result, only while the player has switched sound on. */
export function useResultSound(result: unknown): void {
  const { soundEnabled } = useContext(PreferencesContext)
  useEffect(() => {
    if (result !== null && result !== undefined && soundEnabled) playResultSound()
    // Only a new result plays a sound; switching the setting on does not replay the last one.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [result])
}
