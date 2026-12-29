/**
 * Explicit 8-state Voice Call State Machine for continuous hands-free calls.
 * Prevents overlapping audio, illegal mic activation while AI is speaking,
 * and unwanted transitions after transfer/completion.
 */

export const VOICE_STATES = Object.freeze({
  IDLE: 'IDLE',
  LISTENING: 'LISTENING',
  CUSTOMER_SPEAKING: 'CUSTOMER_SPEAKING',
  PROCESSING: 'PROCESSING',
  AI_SPEAKING: 'AI_SPEAKING',
  WAITING_FOR_CUSTOMER: 'WAITING_FOR_CUSTOMER',
  TRANSFERRED: 'TRANSFERRED',
  COMPLETED: 'COMPLETED',
})

export const ALLOWED_TRANSITIONS = Object.freeze({
  IDLE: ['AI_SPEAKING', 'LISTENING', 'WAITING_FOR_CUSTOMER', 'PROCESSING', 'COMPLETED'],
  LISTENING: ['CUSTOMER_SPEAKING', 'PROCESSING', 'AI_SPEAKING', 'WAITING_FOR_CUSTOMER', 'TRANSFERRED', 'COMPLETED', 'IDLE'],
  CUSTOMER_SPEAKING: ['PROCESSING', 'LISTENING', 'WAITING_FOR_CUSTOMER', 'AI_SPEAKING', 'TRANSFERRED', 'COMPLETED'],
  PROCESSING: ['AI_SPEAKING', 'LISTENING', 'WAITING_FOR_CUSTOMER', 'TRANSFERRED', 'COMPLETED'],
  AI_SPEAKING: ['LISTENING', 'WAITING_FOR_CUSTOMER', 'PROCESSING', 'TRANSFERRED', 'COMPLETED', 'IDLE'],
  WAITING_FOR_CUSTOMER: ['LISTENING', 'CUSTOMER_SPEAKING', 'PROCESSING', 'AI_SPEAKING', 'TRANSFERRED', 'COMPLETED', 'IDLE'],
  TRANSFERRED: ['IDLE', 'AI_SPEAKING', 'LISTENING'], // only when starting a fresh call
  COMPLETED: ['IDLE', 'AI_SPEAKING', 'LISTENING'],   // only when starting a fresh call
})

export const VOICE_STATE_META = Object.freeze({
  IDLE: { label: 'Idle', badge: 'badge-gray' },
  LISTENING: { label: 'Listening to Customer', badge: 'badge-green' },
  CUSTOMER_SPEAKING: { label: 'Customer Speaking', badge: 'badge-blue' },
  PROCESSING: { label: 'Processing Question', badge: 'badge-purple' },
  AI_SPEAKING: { label: 'AI Speaking', badge: 'badge-amber' },
  WAITING_FOR_CUSTOMER: { label: 'Waiting for Customer', badge: 'badge-gray' },
  TRANSFERRED: { label: 'Transferred', badge: 'badge-purple' },
  COMPLETED: { label: 'Completed', badge: 'badge-gray' },
})

export function canTransition(fromState, toState) {
  if (!fromState || !toState) return false
  if (fromState === toState) return true
  const allowed = ALLOWED_TRANSITIONS[fromState]
  return Array.isArray(allowed) && allowed.includes(toState)
}

export function transitionVoiceState(fromState, toState) {
  return canTransition(fromState, toState) ? toState : fromState
}

export function isTerminalState(state) {
  return state === VOICE_STATES.COMPLETED || state === VOICE_STATES.TRANSFERRED
}

export function canResumeListening(state, callStatus, autoListenEnabled, micPermission) {
  if (callStatus !== 'IN_PROGRESS') return false
  if (!autoListenEnabled) return false
  if (micPermission === 'DENIED' || micPermission === 'UNAVAILABLE') return false
  if (isTerminalState(state)) return false
  if (state === VOICE_STATES.AI_SPEAKING || state === VOICE_STATES.PROCESSING) return false
  return true
}

/**
 * Deduplicates and validates candidate transcripts before sending to the backend.
 * Blocks empty strings, partial noise, exact repeats inside windowMs, and AI-echo feedback.
 */
export function shouldAcceptTranscript(transcript, {
  lastSubmittedText = '',
  lastSubmittedAt = 0,
  lastAiReply = '',
  now = Date.now(),
  dedupeWindowMs = 3500,
  voiceState = VOICE_STATES.LISTENING,
} = {}) {
  if (voiceState === VOICE_STATES.AI_SPEAKING || voiceState === VOICE_STATES.PROCESSING) {
    return { accept: false, reason: 'AI_BUSY' }
  }
  const clean = String(transcript || '').trim()
  if (clean.length < 2) {
    return { accept: false, reason: 'EMPTY_OR_TOO_SHORT' }
  }
  const norm = normalizeForCompare(clean)
  if (!norm) {
    return { accept: false, reason: 'EMPTY_NORMALIZED' }
  }
  if (lastSubmittedText && norm === normalizeForCompare(lastSubmittedText) && (now - lastSubmittedAt) < dedupeWindowMs) {
    return { accept: false, reason: 'DUPLICATE_RECENT' }
  }
  // Echo guard: if captured text is a large exact substring of what the AI just spoke aloud
  const normAi = normalizeForCompare(lastAiReply)
  if (normAi.length >= 20 && norm.length >= 16 && normAi.includes(norm)) {
    return { accept: false, reason: 'AI_ECHO' }
  }
  return { accept: true, text: clean }
}

function normalizeForCompare(str) {
  return String(str || '')
    .toLowerCase()
    .replace(/[^\p{L}\p{M}\p{N}\s]/gu, ' ')
    .replace(/\s+/g, ' ')
    .trim()
}

