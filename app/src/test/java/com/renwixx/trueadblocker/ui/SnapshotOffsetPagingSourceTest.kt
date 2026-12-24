package com.renwixx.trueadblocker.ui

import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapshotOffsetPagingSourceTest {
	@Test
	fun load_refreshFromUnalignedOffset_returnsPageWithStartOffsetAsPrevKey() = runBlocking {
		// Given
		val source = createRangePagingSource(100)

		// When
		val actualResult = source.load(
			PagingSource.LoadParams.Refresh(key = 30, loadSize = 50, placeholdersEnabled = false),
		) as PagingSource.LoadResult.Page

		// Then
		assertEquals((30 until 80).toList(), actualResult.data)
		assertEquals(30, actualResult.prevKey)
		assertEquals(80, actualResult.nextKey)
	}

	@Test
	fun load_prependFromUnalignedOffset_loadsPrefixWithoutOverlap() = runBlocking {
		// Given
		val source = createRangePagingSource(100)

		// When
		val actualResult = source.load(
			PagingSource.LoadParams.Prepend(key = 30, loadSize = 50, placeholdersEnabled = false),
		) as PagingSource.LoadResult.Page

		// Then
		assertEquals((0 until 30).toList(), actualResult.data)
		assertNull(actualResult.prevKey)
		assertEquals(30, actualResult.nextKey)
	}

	@Test
	fun load_prependFromZeroOffset_returnsEmptyTerminalPage() = runBlocking {
		// Given
		val source = createRangePagingSource(100)

		// When
		val actualResult = source.load(
			PagingSource.LoadParams.Prepend(key = 0, loadSize = 50, placeholdersEnabled = false),
		) as PagingSource.LoadResult.Page

		// Then
		assertEquals(emptyList<Int>(), actualResult.data)
		assertNull(actualResult.prevKey)
		assertNull(actualResult.nextKey)
	}

	@Test
	fun load_appendAtEndOfDataset_returnsRemainingItemsWithNullNextKey() = runBlocking {
		// Given
		val source = createRangePagingSource(100)

		// When
		val actualResult = source.load(
			PagingSource.LoadParams.Append(key = 80, loadSize = 50, placeholdersEnabled = false),
		) as PagingSource.LoadResult.Page

		// Then
		assertEquals((80 until 100).toList(), actualResult.data)
		assertEquals(80, actualResult.prevKey)
		assertNull(actualResult.nextKey)
	}

	@Test
	fun load_prependRefreshAndAppendCombined_reconstructsDatasetWithoutDuplicates() = runBlocking {
		// Given
		val expectedDataset = (0 until 100).toList()
		val source = createRangePagingSource(100)

		// When
		val refresh = source.load(
			PagingSource.LoadParams.Refresh(key = 30, loadSize = 50, placeholdersEnabled = false),
		) as PagingSource.LoadResult.Page
		val prepend = source.load(
			PagingSource.LoadParams.Prepend(key = refresh.prevKey!!, loadSize = 50, placeholdersEnabled = false),
		) as PagingSource.LoadResult.Page
		val append = source.load(
			PagingSource.LoadParams.Append(key = refresh.nextKey!!, loadSize = 50, placeholdersEnabled = false),
		) as PagingSource.LoadResult.Page
		val actualCombined = prepend.data + refresh.data + append.data

		// Then
		assertEquals(expectedDataset, actualCombined)
		assertEquals(expectedDataset.size, actualCombined.toSet().size)
	}

	@Test
	fun load_loaderThrowsException_returnsLoadResultError() = runBlocking {
		// Given
		val expectedError = IllegalStateException("database unavailable")
		val source = MainViewModel.SnapshotOffsetPagingSource<Int> { _, _ -> throw expectedError }

		// When
		val actualResult = source.load(
			PagingSource.LoadParams.Refresh(key = 0, loadSize = 20, placeholdersEnabled = false),
		)

		// Then
		assertTrue(actualResult is PagingSource.LoadResult.Error)
		assertEquals(expectedError, (actualResult as PagingSource.LoadResult.Error).throwable)
	}

	@Test
	fun getRefreshKey_anchorInsideMiddlePage_returnsPageStartOffset() {
		// Given
		val source = createRangePagingSource(100)
		val prepend = PagingSource.LoadResult.Page(data = (0 until 30).toList(), prevKey = null, nextKey = 30)
		val refresh = PagingSource.LoadResult.Page(data = (30 until 80).toList(), prevKey = 30, nextKey = 80)
		val append = PagingSource.LoadResult.Page(data = (80 until 100).toList(), prevKey = 80, nextKey = null)
		val pagingState = PagingState(
			pages = listOf(prepend, refresh, append),
			anchorPosition = 45,
			config = PagingConfig(pageSize = 50),
			leadingPlaceholderCount = 0,
		)

		// When
		val actualRefreshKey = source.getRefreshKey(pagingState)

		// Then
		assertEquals(30, actualRefreshKey)
	}

	private fun createRangePagingSource(size: Int): MainViewModel.SnapshotOffsetPagingSource<Int> {
		val dataset = (0 until size).toList()
		return MainViewModel.SnapshotOffsetPagingSource { limit, offset ->
			if (offset >= dataset.size) emptyList()
			else dataset.subList(offset, (offset + limit).coerceAtMost(dataset.size))
		}
	}
}
