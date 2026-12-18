/**
 * The only sound effect (W6-5): one short, quiet tone when a round's result is shown, made with the Web Audio
 * API (no audio file, no dependency, no CSP change). Deliberately the same for every result, won or lost, so
 * winning is not rewarded with a more exciting sound. Does nothing where Web Audio is missing.
 */
let context: AudioContext | null = null

function audioContext(): AudioContext | null {
  if (context !== null) return context
  const Constructor = (globalThis as { AudioContext?: typeof AudioContext }).AudioContext
  if (Constructor === undefined) return null
  context = new Constructor()
  return context
}

export function playResultSound(): void {
  const audio = audioContext()
  if (audio === null) return
  if (audio.state === 'suspended') void audio.resume()
  const start = audio.currentTime
  const tone = audio.createOscillator()
  const volume = audio.createGain()
  tone.type = 'sine'
  tone.frequency.setValueAtTime(660, start)
  // A soft envelope: 10 ms in, gone after 0.25 s.
  volume.gain.setValueAtTime(0.0001, start)
  volume.gain.exponentialRampToValueAtTime(0.08, start + 0.01)
  volume.gain.exponentialRampToValueAtTime(0.0001, start + 0.25)
  tone.connect(volume).connect(audio.destination)
  tone.start(start)
  tone.stop(start + 0.26)
}
