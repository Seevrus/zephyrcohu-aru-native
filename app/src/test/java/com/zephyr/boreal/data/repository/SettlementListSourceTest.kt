package com.zephyr.boreal.data.repository

import com.zephyr.boreal.domain.model.Receipt
import com.zephyr.boreal.domain.model.Round
import com.zephyr.boreal.domain.model.RoundPartnerList
import com.zephyr.boreal.domain.model.RoundStore
import com.zephyr.boreal.domain.model.RoundUser
import com.zephyr.boreal.domain.model.SettlementScope
import com.zephyr.boreal.domain.model.User
import com.zephyr.boreal.domain.model.UserState
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.receipts.ReceiptsStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class SettlementListSourceTest {
  private val userRepository: UserRepository = mock()
  private val receiptsStore: ReceiptsStore = mock()
  private val roundsRepository: RoundsRepository = mock()
  private val connectivityObserver: ConnectivityObserver = mock()

  private val receiptsFlow = MutableStateFlow<List<Receipt>>(emptyList())
  private val isOnline = MutableStateFlow(true)

  private fun round(
    id: Int,
    finished: Boolean,
  ) = Round(
    id = id,
    user = RoundUser(id = 1, userName = "user1", name = "Kovács Béla"),
    store = RoundStore(id = 2, code = "K1", name = "Kamion 1"),
    partnerList = RoundPartnerList(id = 3, name = "Északi kör"),
    yearCode = 2026,
    roundStarted = "2026-12-10",
    roundFinished = if (finished) "2026-12-10" else null,
    lastSerialNumber = null,
  )

  private fun user(
    lastRound: Round?,
    state: UserState,
  ): User =
    User(
      id = 1,
      userName = "user1",
      state = state,
      name = "Kovács Béla",
      phoneNumber = null,
      isDev = false,
      roles = emptyList(),
      storeInUseId = 2,
      storeOwnedId = null,
      lastActive = "",
      createdAt = "",
      updatedAt = "",
      company = mock(),
      lastRound = lastRound,
    )

  private suspend fun TestScope.source(
    lastRound: Round? = round(18, finished = false),
    cachedDay: List<Round> = listOf(round(17, finished = true)),
    isDaySynced: Boolean = true,
    state: UserState = UserState.ON_ROUND,
  ): SettlementListSource {
    whenever(userRepository.getCurrentUser()).thenReturn(flowOf(ApiResource.Success(user(lastRound, state))))
    whenever(receiptsStore.receipts).thenReturn(receiptsFlow)
    whenever(roundsRepository.observeDay("2026-12-10")).thenReturn(flowOf(cachedDay))
    whenever(roundsRepository.observeDaySynced("2026-12-10")).thenReturn(flowOf(isDaySynced))
    whenever(roundsRepository.isDaySynced("2026-12-10")).thenReturn(isDaySynced)
    whenever(connectivityObserver.isInternetReachable).thenReturn(isOnline)

    return SettlementListSource(
      userRepository,
      receiptsStore,
      roundsRepository,
      connectivityObserver,
      UnconfinedTestDispatcher(testScheduler),
    )
  }

  @Test
  fun `the round scope lists the current round alone`() =
    runTest {
      val print = source().observe(flowOf(SettlementScope.ROUND), isClosing = false, fetchMissingDay = false).first()

      assertEquals(1, print.roundCount)
      assertEquals(1, print.settlement!!.rounds.size)
      assertTrue(print.text!!.contains("Állapot  : Folyamatban"))
    }

  @Test
  fun `the day scope adds the cached rounds of the day`() =
    runTest {
      val print = source().observe(flowOf(SettlementScope.DAY), isClosing = false, fetchMissingDay = false).first()

      assertEquals(2, print.roundCount)
      assertEquals(2, print.settlement!!.rounds.size)
      assertTrue(print.text!!.contains("Nap      : 2026.12.10 (2 kör)"))
      assertFalse(print.isEarlierRoundsMissing)
    }

  @Test
  fun `the day list is named after the day, the round list after the round`() =
    runTest {
      val source = source()

      val day = source.observe(flowOf(SettlementScope.DAY), isClosing = false, fetchMissingDay = false).first()
      val round = source.observe(flowOf(SettlementScope.ROUND), isClosing = false, fetchMissingDay = false).first()

      assertEquals("korelszamolas_nap_2026-12-10.txt", day.suggestedFileName)
      assertTrue(round.suggestedFileName.startsWith("korelszamolas_Kamion 1_18_"))
    }

  @Test
  fun `a day that was never synced is reported as missing earlier rounds`() =
    runTest {
      val print =
        source(cachedDay = emptyList(), isDaySynced = false)
          .observe(flowOf(SettlementScope.DAY), isClosing = false, fetchMissingDay = false)
          .first()

      assertTrue(print.isEarlierRoundsMissing)
      assertEquals(1, print.roundCount)
    }

  @Test
  fun `a running round is listed from the phone as in progress`() =
    runTest {
      val print = source().observe(flowOf(SettlementScope.ROUND), isClosing = false, fetchMissingDay = false).first()

      assertTrue(print.isOnRound)
      assertTrue(print.text!!.contains("Folyamatban"))
    }

  @Test
  fun `the closing screen lists the round from the phone as closed`() =
    runTest {
      val print =
        source(state = UserState.IDLE, lastRound = round(18, finished = true))
          .observe(flowOf(SettlementScope.ROUND), isClosing = true, fetchMissingDay = false)
          .first()

      assertFalse(print.isOnRound)
      assertTrue(print.text!!.contains("Lezárva"))
    }

  @Test
  fun `outside a round the last round and its day are listed from the cache, all closed`() =
    runTest {
      val print =
        source(
          state = UserState.IDLE,
          lastRound = round(18, finished = true),
          cachedDay = listOf(round(18, finished = true), round(17, finished = true)),
        ).observe(flowOf(SettlementScope.DAY), isClosing = false, fetchMissingDay = false)
          .first()

      assertFalse(print.isOnRound)
      assertEquals(2, print.roundCount)
      assertFalse(print.text!!.contains("Folyamatban"))
    }

  @Test
  fun `outside a round a day that was never synced is fetched when online`() =
    runTest {
      source(state = UserState.IDLE, lastRound = round(18, finished = true), isDaySynced = false)
        .observe(flowOf(SettlementScope.DAY), isClosing = false, fetchMissingDay = true)
        .first()

      verify(roundsRepository).refreshDayInBackground("2026-12-10")
    }

  @Test
  fun `a user without a round has nothing to print`() =
    runTest {
      val print =
        source(
          lastRound = null,
        ).observe(flowOf(SettlementScope.DAY), isClosing = false, fetchMissingDay = false).first()

      assertNull(print.text)
      assertNull(print.settlement)
    }

  @Test
  fun `an online phone fetches a day that was never synced when asked to`() =
    runTest {
      source(
        isDaySynced = false,
      ).observe(flowOf(SettlementScope.DAY), isClosing = false, fetchMissingDay = true).first()

      verify(roundsRepository).refreshDayInBackground("2026-12-10")
    }

  @Test
  fun `an offline phone, a synced day or a caller that did not ask fetches nothing`() =
    runTest {
      isOnline.value = false
      source(
        isDaySynced = false,
      ).observe(flowOf(SettlementScope.DAY), isClosing = false, fetchMissingDay = true).first()
      isOnline.value = true
      source(
        isDaySynced = true,
      ).observe(flowOf(SettlementScope.DAY), isClosing = false, fetchMissingDay = true).first()
      source(
        isDaySynced = false,
      ).observe(flowOf(SettlementScope.DAY), isClosing = false, fetchMissingDay = false).first()

      verify(roundsRepository, never()).refreshDayInBackground("2026-12-10")
    }
}
