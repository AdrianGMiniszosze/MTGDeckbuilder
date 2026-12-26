package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.model.SetDTO;
import com.deckbuilder.apigenerator.openapi.api.model.SetListResponseDTO;
import com.deckbuilder.mtgdeckbuilder.application.SetService;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.SetMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.SetNotFoundException;
import com.deckbuilder.mtgdeckbuilder.model.Set;
import com.deckbuilder.mtgdeckbuilder.model.SetListResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Set Controller Tests")
class SetControllerTest {

	@Mock
	private SetService setService;

	@Mock
	private SetMapper setMapper;

	private SetController setController;

	private Set testSet;
	private SetDTO testSetDTO;

	@BeforeEach
	void setUp() {
		this.setController = new SetController(this.setService, this.setMapper, new PaginationConfig());
		this.testSet = new Set();
		this.testSet.setId(1L);
		this.testSet.setName("Core Set 2021");

		this.testSetDTO = SetDTO.builder().id(1).name("Core Set 2021").build();
	}

	@Test
	@DisplayName("Should list sets in the paginated wrapper")
	void shouldListAllSets() {
		// Given
		final Set set2 = new Set();
		set2.setId(2L);
		set2.setName("Zendikar Rising");

		final SetDTO setDTO2 = SetDTO.builder().id(2).name("Zendikar Rising").build();
		final List<Set> sets = List.of(this.testSet, set2);
		final List<SetDTO> setDTOs = List.of(this.testSetDTO, setDTO2);

		when(this.setService.findAll(10, 0, null)).thenReturn(SetListResult.of(sets, 2));
		when(this.setMapper.toSetDTOs(sets)).thenReturn(setDTOs);

		// When
		final ResponseEntity<SetListResponseDTO> response = this.setController.listSets(null, 10, 0);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().getSets()).hasSize(2);
		assertThat(response.getBody().getSets().getFirst().getName()).isEqualTo("Core Set 2021");
		assertThat(response.getBody().getTotal_count()).isEqualTo(2);
		assertThat(response.getBody().getPage_info().getCurrent_page()).isZero();
		assertThat(response.getBody().getPage_info().getPage_size()).isEqualTo(10);
		assertThat(response.getBody().getPage_info().getTotal_pages()).isEqualTo(1);
		assertThat(response.getBody().getPage_info().getHas_next_page()).isFalse();
		assertThat(response.getBody().getPage_info().getHas_previous_page()).isFalse();
		verify(this.setService).findAll(10, 0, null);
	}

	@Test
	@DisplayName("Should use default pagination when parameters are null")
	void shouldUseDefaultPagination_WhenParametersAreNull() {
		// Given
		when(this.setService.findAll(20, 0, null)).thenReturn(SetListResult.of(List.of(this.testSet), 1));
		when(this.setMapper.toSetDTOs(List.of(this.testSet))).thenReturn(List.of(this.testSetDTO));

		// When
		final ResponseEntity<SetListResponseDTO> response = this.setController.listSets(null, null, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().getPage_info().getPage_size()).isEqualTo(20);
		assertThat(response.getBody().getPage_info().getCurrent_page()).isZero();
		verify(this.setService).findAll(20, 0, null);
	}

	@Test
	@DisplayName("Should forward the search query")
	void shouldForwardSearchQuery() {
		// Given
		when(this.setService.findAll(20, 0, "mh3")).thenReturn(SetListResult.of(List.of(), 0));
		when(this.setMapper.toSetDTOs(List.of())).thenReturn(List.of());

		// When
		final ResponseEntity<SetListResponseDTO> response = this.setController.listSets("mh3", null, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().getSets()).isEmpty();
		assertThat(response.getBody().getTotal_count()).isZero();
		assertThat(response.getBody().getPage_info().getTotal_pages()).isZero();
		assertThat(response.getBody().getPage_info().getHas_next_page()).isFalse();
		verify(this.setService).findAll(20, 0, "mh3");
	}

	@Test
	@DisplayName("Should clamp an oversized page size and a negative page")
	void shouldClampPagination() {
		// Given
		when(this.setService.findAll(100, 0, null)).thenReturn(SetListResult.of(List.of(this.testSet), 1));
		when(this.setMapper.toSetDTOs(List.of(this.testSet))).thenReturn(List.of(this.testSetDTO));

		// When
		final ResponseEntity<SetListResponseDTO> response = this.setController.listSets(null, 500, -5);

		// Then
		assertThat(response.getBody().getPage_info().getPage_size()).isEqualTo(100);
		assertThat(response.getBody().getPage_info().getCurrent_page()).isZero();
		verify(this.setService).findAll(100, 0, null);
	}

	@Test
	@DisplayName("Should clamp a non-positive page size to one")
	void shouldClampMinimumPageSize() {
		// Given
		when(this.setService.findAll(1, 0, null)).thenReturn(SetListResult.of(List.of(this.testSet), 1));
		when(this.setMapper.toSetDTOs(List.of(this.testSet))).thenReturn(List.of(this.testSetDTO));

		// When
		final ResponseEntity<SetListResponseDTO> response = this.setController.listSets(null, 0, null);

		// Then
		assertThat(response.getBody().getPage_info().getPage_size()).isEqualTo(1);
		verify(this.setService).findAll(1, 0, null);
	}

	@Test
	@DisplayName("Should get set by ID when it exists")
	void shouldGetSetById_WhenExists() {
		// Given
		when(this.setService.findById(1L)).thenReturn(Optional.of(this.testSet));
		when(this.setMapper.toSetDTO(this.testSet)).thenReturn(this.testSetDTO);

		// When
		final ResponseEntity<SetDTO> response = this.setController.getSetById(1);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().getId()).isEqualTo(1);
		assertThat(response.getBody().getName()).isEqualTo("Core Set 2021");
		verify(this.setService).findById(1L);
	}

	@Test
	@DisplayName("Should throw exception when set not found")
	void shouldReturn404_WhenSetNotFound() {
		// Given
		when(this.setService.findById(999L)).thenReturn(Optional.empty());

		// When/Then
		assertThatThrownBy(() -> this.setController.getSetById(999)).isInstanceOf(SetNotFoundException.class)
				.hasMessageContaining("Set not found with id: 999");

		verify(this.setService).findById(999L);
	}
}
