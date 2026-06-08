package com.example.myapplication.logic

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Valid states for a racing session lifecycle.
 */
enum class RaceState {
    IDLE,       // Default state, no racer selected
    PREPARED,   // Racer selected and settings loaded locally
    ARMED,      // Hardware synchronized with settings
    RUNNING,    // Race in progress, timer active
    FINISHED,   // Target laps reached or finish signal received
    REVIEW      // Summary open, user adding penalties or finalizing
}

/**
 * Specific business actions that require state validation.
 */
enum class RaceAction {
    SELECT_RACER,
    APPLY_SETTINGS,
    START_TIMER,
    RECORD_LAP,
    EDIT_PENALTIES,
    PUBLISH_RESULT,
    RESET
}

/**
 * Production-grade State Manager to ensure race integrity.
 * Enforces strict transition rules and action validation.
 */
class RaceStateManager {
    private val _currentState = MutableStateFlow(RaceState.IDLE)
    val currentState: StateFlow<RaceState> = _currentState.asStateFlow()

    /**
     * Attempts to transition to a new state.
     * @return true if the transition followed valid rules, false otherwise.
     */
    fun transitionTo(nextState: RaceState): Boolean {
        val current = _currentState.value

        // Safety: Reset to IDLE is allowed from any state
        if (nextState == RaceState.IDLE) {
            _currentState.value = RaceState.IDLE
            return true
        }

        // Production logic: Support both strict sequential flow and "shortcuts" for manual overrides
        // Rules:
        // 1. Cannot go backwards except to IDLE (handled above)
        // 2. Cannot skip FINISHED once RUNNING
        // 3. Can skip PREPARED if going straight to ARMED (Apply All)
        
        val isValid = when (current) {
            RaceState.IDLE -> nextState == RaceState.PREPARED || nextState == RaceState.ARMED || nextState == RaceState.RUNNING
            RaceState.PREPARED -> nextState == RaceState.ARMED || nextState == RaceState.RUNNING
            RaceState.ARMED -> nextState == RaceState.RUNNING
            RaceState.RUNNING -> nextState == RaceState.FINISHED
            RaceState.FINISHED -> nextState == RaceState.REVIEW || nextState == RaceState.IDLE
            RaceState.REVIEW -> nextState == RaceState.IDLE
        }

        if (isValid) {
            _currentState.value = nextState
        }
        return isValid
    }

    /**
     * Business logic validation to check if an action can be performed now.
     */
    fun canPerformAction(action: RaceAction): Boolean {
        val current = _currentState.value
        return when (action) {
            RaceAction.SELECT_RACER -> true
            RaceAction.APPLY_SETTINGS -> current == RaceState.IDLE || current == RaceState.PREPARED || current == RaceState.ARMED
            RaceAction.START_TIMER -> current == RaceState.ARMED || current == RaceState.IDLE || current == RaceState.PREPARED
            RaceAction.RECORD_LAP -> current == RaceState.RUNNING
            RaceAction.EDIT_PENALTIES -> current == RaceState.FINISHED || current == RaceState.REVIEW
            RaceAction.PUBLISH_RESULT -> current == RaceState.FINISHED || current == RaceState.REVIEW
            RaceAction.RESET -> true
        }
    }

    fun isAtLeast(state: RaceState): Boolean {
        return currentState.value.ordinal >= state.ordinal
    }
}
