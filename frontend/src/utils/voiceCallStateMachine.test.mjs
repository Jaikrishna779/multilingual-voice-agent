import test from 'node:test'
import assert from 'node:assert/strict'
import {
  VOICE_STATES,
  canTransition,
  transitionVoiceState,
  canResumeListening,
  shouldAcceptTranscript,
} from './voiceCallStateMachine.js'

test('Voice state machine allows valid hands-free call lifecycle transitions', () => {
  assert.equal(canTransition(VOICE_STATES.IDLE, VOICE_STATES.AI_SPEAKING), true)
  assert.equal(canTransition(VOICE_STATES.AI_SPEAKING, VOICE_STATES.LISTENING), true)
  assert.equal(canTransition(VOICE_STATES.LISTENING, VOICE_STATES.CUSTOMER_SPEAKING), true)
  assert.equal(canTransition(VOICE_STATES.CUSTOMER_SPEAKING, VOICE_STATES.PROCESSING), true)
  assert.equal(canTransition(VOICE_STATES.PROCESSING, VOICE_STATES.AI_SPEAKING), true)
  assert.equal(canTransition(VOICE_STATES.LISTENING, VOICE_STATES.WAITING_FOR_CUSTOMER), true)
  assert.equal(canTransition(VOICE_STATES.LISTENING, VOICE_STATES.TRANSFERRED), true)
  assert.equal(canTransition(VOICE_STATES.LISTENING, VOICE_STATES.COMPLETED), true)
})

test('Voice state machine blocks illegal transitions after completion or transfer', () => {
  assert.equal(transitionVoiceState(VOICE_STATES.COMPLETED, VOICE_STATES.CUSTOMER_SPEAKING), VOICE_STATES.COMPLETED)
  assert.equal(transitionVoiceState(VOICE_STATES.TRANSFERRED, VOICE_STATES.PROCESSING), VOICE_STATES.TRANSFERRED)
  assert.equal(canResumeListening(VOICE_STATES.AI_SPEAKING, 'IN_PROGRESS', true, 'GRANTED'), false)
  assert.equal(canResumeListening(VOICE_STATES.PROCESSING, 'IN_PROGRESS', true, 'GRANTED'), false)
  assert.equal(canResumeListening(VOICE_STATES.LISTENING, 'IN_PROGRESS', false, 'GRANTED'), false)
  assert.equal(canResumeListening(VOICE_STATES.LISTENING, 'IN_PROGRESS', true, 'DENIED'), false)
  assert.equal(canResumeListening(VOICE_STATES.COMPLETED, 'COMPLETED', true, 'GRANTED'), false)
  assert.equal(canResumeListening(VOICE_STATES.LISTENING, 'IN_PROGRESS', true, 'GRANTED'), true)
})

test('Transcript guard blocks empty, busy, duplicate, and AI-echo transcripts', () => {
  const now = 10000
  assert.equal(shouldAcceptTranscript('', { now }).accept, false)
  assert.equal(shouldAcceptTranscript(' ', { now }).accept, false)
  assert.equal(shouldAcceptTranscript('hello', { now, voiceState: VOICE_STATES.AI_SPEAKING }).reason, 'AI_BUSY')
  assert.equal(shouldAcceptTranscript('hello', { now, voiceState: VOICE_STATES.PROCESSING }).reason, 'AI_BUSY')

  // Duplicate inside 3.5s window rejected; after window accepted
  assert.equal(
    shouldAcceptTranscript('What is my balance?', {
      now,
      lastSubmittedText: 'what is my balance',
      lastSubmittedAt: now - 1500,
    }).reason,
    'DUPLICATE_RECENT'
  )
  assert.equal(
    shouldAcceptTranscript('What is my balance?', {
      now,
      lastSubmittedText: 'what is my balance',
      lastSubmittedAt: now - 5000,
    }).accept,
    true
  )

  // AI echo rejected
  assert.equal(
    shouldAcceptTranscript('please complete secure customer authentication', {
      now,
      lastAiReply: 'Please complete secure customer authentication first so I can check your balance.',
    }).reason,
    'AI_ECHO'
  )

  // Normal multilingual Telugu/Hindi/English accepted
  assert.equal(shouldAcceptTranscript('నాకు హోమ్ లోన్ కావాలి', { now }).accept, true)
  assert.equal(shouldAcceptTranscript('मेरा बैलेंस कितना है?', { now }).accept, true)
})

