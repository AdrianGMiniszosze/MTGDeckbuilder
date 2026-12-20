package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.SharedApi;
import com.deckbuilder.apigenerator.openapi.api.model.DeckCopyRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.SharedDeckDTO;
import com.deckbuilder.mtgdeckbuilder.application.DeckShareLinkService;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.ShareLinkMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequiredArgsConstructor
public class SharedDeckController implements SharedApi {

	private final DeckShareLinkService deckShareLinkService;
	private final ShareLinkMapper shareLinkMapper;
	private final DeckMapper deckMapper;
	private final CurrentActorProvider currentActorProvider;

	@Override
	public ResponseEntity<SharedDeckDTO> getSharedDeck(String token) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
			.body(this.shareLinkMapper.toDto(this.deckShareLinkService.readShared(token)));
	}

	@Override
	public ResponseEntity<DeckDTO> copySharedDeck(String token,
			@Valid @RequestBody(required = false) DeckCopyRequestDTO deckCopyRequestDTO) {
		final Actor actor = this.currentActorProvider.requireActor();
		final String requestedName = deckCopyRequestDTO != null ? deckCopyRequestDTO.getDeck_name() : null;
		final var copy = this.deckShareLinkService.copyShared(token, requestedName, actor.userId());
		return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
			.body(this.deckMapper.toDeckDTO(copy.deck(), copy.validation()));
	}
}
