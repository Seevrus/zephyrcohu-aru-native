package com.zephyr.boreal.data.repository

import com.zephyr.boreal.di.DefaultDispatcher
import com.zephyr.boreal.domain.model.Settlement
import com.zephyr.boreal.domain.model.SettlementScope
import com.zephyr.boreal.domain.model.UserState
import com.zephyr.boreal.domain.model.day
import com.zephyr.boreal.domain.utils.DevPrintFileNameBuilder
import com.zephyr.boreal.domain.utils.PrintEndErrandTextBuilder
import com.zephyr.boreal.domain.utils.SettlementComposer
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.receipts.ReceiptsStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.time.LocalDateTime
import javax.inject.Inject

/** What a settlement screen shows and prints; [text] is null when the user has no round to list. */
data class SettlementPrint(
  val text: String? = null,
  val settlement: Settlement? = null,
  val suggestedFileName: String = "",
  val roundCount: Int = 0,
  val receiptCount: Int = 0,
  val isEarlierRoundsMissing: Boolean = false,
  val isOnRound: Boolean = false,
)

/**
 * The settlement list of the user's current round, or of its whole day, as text to print. It reads
 * only what is on the phone, so it works offline: the phone's own receipts for the current round
 * and the cached rounds of the day for the earlier ones.
 */
class SettlementListSource
  @Inject
  constructor(
    private val userRepository: UserRepository,
    private val receiptsStore: ReceiptsStore,
    private val roundsRepository: RoundsRepository,
    private val connectivityObserver: ConnectivityObserver,
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
  ) {
    /**
     * @param isClosing the screen shown right after the round was closed, when the phone still holds
     *   its receipts. Elsewhere, the phone's receipts are listed only while a round runs; after it,
     *   the last round and its day come from the rounds that the server has.
     * @param fetchMissingDay fetch the day's rounds now if the phone is online and never synced them
     */
    fun observe(
      scope: Flow<SettlementScope>,
      isClosing: Boolean,
      fetchMissingDay: Boolean,
    ): Flow<SettlementPrint> =
      flow {
        val user = userRepository.getCurrentUser().first().getOrNull()
        val round = user?.lastRound

        if (user == null || round == null) {
          emit(SettlementPrint())
          return@flow
        }

        val day = round.day
        val isOnRound = !isClosing && user.state == UserState.ON_ROUND
        val usesPhoneReceipts = isClosing || isOnRound

        if (fetchMissingDay && connectivityObserver.isInternetReachable.value && !roundsRepository.isDaySynced(day)) {
          roundsRepository.refreshDayInBackground(day)
        }

        emitAll(
          combine(
            receiptsStore.receipts,
            roundsRepository.observeDay(day),
            roundsRepository.observeDaySynced(day),
            scope,
          ) { receipts, cachedDayRounds, isDaySynced, selected ->
            val settlement =
              SettlementComposer.compose(
                scope = selected,
                userName = user.userName,
                name = user.name,
                round = round,
                receipts = if (usesPhoneReceipts) receipts else null,
                isInProgress = isOnRound,
                cachedDayRounds = cachedDayRounds,
              )

            SettlementPrint(
              text = PrintEndErrandTextBuilder.build(settlement, LocalDateTime.now()),
              settlement = settlement,
              suggestedFileName =
                if (selected == SettlementScope.DAY) {
                  DevPrintFileNameBuilder.buildForDay(day)
                } else {
                  DevPrintFileNameBuilder.buildForRound(round)
                },
              roundCount = settlement.rounds.size,
              receiptCount = settlement.rounds.sumOf { it.receipts.size },
              isEarlierRoundsMissing = selected == SettlementScope.DAY && !isDaySynced,
              isOnRound = isOnRound,
            )
          }.flowOn(defaultDispatcher),
        )
      }
  }
