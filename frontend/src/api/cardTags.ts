import { client, unwrap, unwrapVoid } from './client';
import type { components } from './schema';

export type CanonicalTag = components['schemas']['CanonicalTag'];
export type CanonicalTagRequest = components['schemas']['CanonicalTagRequest'];
export type CanonicalTagFamily = components['schemas']['CanonicalTagFamily'];
export type CanonicalTagVisibility = components['schemas']['CanonicalTagVisibility'];
export type CanonicalTagStatus = components['schemas']['CanonicalTagStatus'];
export type CanonicalTagListResponse = components['schemas']['CanonicalTagListResponse'];
export type CanonicalTagProposal = components['schemas']['CanonicalTagProposal'];
export type CanonicalTagProposalStatus = CanonicalTagProposal['status'];
export type CanonicalTagProposalRequest = components['schemas']['CanonicalTagProposalRequest'];
export type CanonicalTagProposalListResponse = components['schemas']['CanonicalTagProposalListResponse'];
export type CanonicalTagIntensity = components['schemas']['CanonicalTagIntensity'];
export type CanonicalTagConfidence = components['schemas']['CanonicalTagConfidence'];
export type CanonicalCardTagAssignment = components['schemas']['CanonicalCardTagAssignment'];
export type CanonicalCardTagAssignmentRequest =
  components['schemas']['CanonicalCardTagAssignmentRequest'];
export type CanonicalCardTagAssignmentListResponse =
  components['schemas']['CanonicalCardTagAssignmentListResponse'];
export type CanonicalTagAuditEvent = components['schemas']['CanonicalTagAuditEvent'];
export type CanonicalTagAuditListResponse = components['schemas']['CanonicalTagAuditListResponse'];
export type TaggingReviewRequest = components['schemas']['TaggingReviewRequest'];
export type TaggingRecommendation = components['schemas']['TaggingRecommendation'];
export type TaggingRecommendationStatus = TaggingRecommendation['status'];
export type TaggingRecommendationListResponse =
  components['schemas']['TaggingRecommendationListResponse'];
export type TaggingVocabularyGap = components['schemas']['TaggingVocabularyGap'];
export type TaggingVocabularyGapListResponse =
  components['schemas']['TaggingVocabularyGapListResponse'];

export interface ListCanonicalTagsOptions {
  q?: string;
  family?: CanonicalTagFamily;
  visibility?: CanonicalTagVisibility;
  status?: CanonicalTagStatus;
  pageSize?: number;
  pageNumber?: number;
}

export function listCanonicalTags(
  options: ListCanonicalTagsOptions = {},
): Promise<CanonicalTagListResponse> {
  return client
    .GET('/admin/card-tags/tags', {
      params: {
        query: {
          q: options.q,
          family: options.family,
          visibility: options.visibility,
          status: options.status,
          pagesize: options.pageSize,
          pagenumber: options.pageNumber,
        },
      },
    })
    .then(unwrap);
}

export function createCanonicalTag(body: CanonicalTagRequest): Promise<CanonicalTag> {
  return client.POST('/admin/card-tags/tags', { body }).then(unwrap);
}

export function getCanonicalTag(tagId: string): Promise<CanonicalTag> {
  return client
    .GET('/admin/card-tags/tags/{tag_id}', { params: { path: { tag_id: tagId } } })
    .then(unwrap);
}

export function updateCanonicalTag(
  tagId: string,
  body: CanonicalTagRequest,
): Promise<CanonicalTag> {
  return client
    .PUT('/admin/card-tags/tags/{tag_id}', {
      params: { path: { tag_id: tagId } },
      body,
    })
    .then(unwrap);
}

export function addCanonicalTagAlias(tagId: string, aliasKey: string): Promise<CanonicalTag> {
  return client
    .POST('/admin/card-tags/tags/{tag_id}/aliases', {
      params: { path: { tag_id: tagId } },
      body: { alias_key: aliasKey },
    })
    .then(unwrap);
}

export function removeCanonicalTagAlias(tagId: string, aliasKey: string): Promise<void> {
  return client
    .DELETE('/admin/card-tags/tags/{tag_id}/aliases/{alias_key}', {
      params: { path: { tag_id: tagId, alias_key: aliasKey } },
    })
    .then(unwrapVoid);
}

export function mergeCanonicalTag(
  tagId: string,
  targetTagId: string,
): Promise<CanonicalTag> {
  return client
    .POST('/admin/card-tags/tags/{tag_id}/merge', {
      params: { path: { tag_id: tagId } },
      body: { target_tag_id: targetTagId },
    })
    .then(unwrap);
}

export interface ListCanonicalProposalsOptions {
  status?: CanonicalTagProposalStatus;
  pageSize?: number;
  pageNumber?: number;
}

export function listCanonicalProposals(
  options: ListCanonicalProposalsOptions = {},
): Promise<CanonicalTagProposalListResponse> {
  return client
    .GET('/admin/card-tags/proposals', {
      params: {
        query: {
          status: options.status,
          pagesize: options.pageSize,
          pagenumber: options.pageNumber,
        },
      },
    })
    .then(unwrap);
}

export function createCanonicalProposal(
  body: CanonicalTagProposalRequest,
): Promise<CanonicalTagProposal> {
  return client.POST('/admin/card-tags/proposals', { body }).then(unwrap);
}

export function approveCanonicalProposal(proposalId: string): Promise<CanonicalTag> {
  return client
    .POST('/admin/card-tags/proposals/{proposal_id}/approve', {
      params: { path: { proposal_id: proposalId } },
    })
    .then(unwrap);
}

export function rejectCanonicalProposal(
  proposalId: string,
  reviewNote: string,
): Promise<CanonicalTagProposal> {
  return client
    .POST('/admin/card-tags/proposals/{proposal_id}/reject', {
      params: { path: { proposal_id: proposalId } },
      body: { review_note: reviewNote },
    })
    .then(unwrap);
}

export function mergeCanonicalProposal(
  proposalId: string,
  targetTagId: string,
): Promise<CanonicalTagProposal> {
  return client
    .POST('/admin/card-tags/proposals/{proposal_id}/merge', {
      params: { path: { proposal_id: proposalId } },
      body: { target_tag_id: targetTagId },
    })
    .then(unwrap);
}

export function getCanonicalCardTagAssignments(
  cardId: number,
): Promise<CanonicalCardTagAssignmentListResponse> {
  return client
    .GET('/admin/card-tags/cards/{card_id}', {
      params: { path: { card_id: cardId } },
    })
    .then(unwrap);
}

export function upsertCanonicalCardTagAssignment(
  cardId: number,
  tagId: string,
  body: CanonicalCardTagAssignmentRequest,
): Promise<CanonicalCardTagAssignment> {
  return client
    .PUT('/admin/card-tags/cards/{card_id}/assignments/{tag_id}', {
      params: { path: { card_id: cardId, tag_id: tagId } },
      body,
    })
    .then(unwrap);
}

export function deleteCanonicalCardTagAssignment(
  cardId: number,
  tagId: string,
): Promise<void> {
  return client
    .DELETE('/admin/card-tags/cards/{card_id}/assignments/{tag_id}', {
      params: { path: { card_id: cardId, tag_id: tagId } },
    })
    .then(unwrapVoid);
}

export interface ListCanonicalAuditOptions {
  targetId?: string;
  pageSize?: number;
  pageNumber?: number;
}

export function listCanonicalCardTagAudit(
  options: ListCanonicalAuditOptions = {},
): Promise<CanonicalTagAuditListResponse> {
  return client
    .GET('/admin/card-tags/audit', {
      params: {
        query: {
          target_id: options.targetId,
          pagesize: options.pageSize,
          pagenumber: options.pageNumber,
        },
      },
    })
    .then(unwrap);
}

export interface ListTaggingRecommendationsOptions {
  status?: TaggingRecommendationStatus;
  confidence?: CanonicalTagConfidence;
  tagId?: string;
  oracleId?: string;
  runId?: string;
  pageSize?: number;
  pageNumber?: number;
}

export function listTaggingRecommendations(
  options: ListTaggingRecommendationsOptions = {},
): Promise<TaggingRecommendationListResponse> {
  return client
    .GET('/admin/card-tags/recommendations', {
      params: {
        query: {
          status: options.status,
          confidence: options.confidence,
          tag_id: options.tagId,
          oracle_id: options.oracleId,
          run_id: options.runId,
          pagesize: options.pageSize,
          pagenumber: options.pageNumber,
        },
      },
    })
    .then(unwrap);
}

export function getTaggingRecommendation(
  recommendationId: string,
): Promise<TaggingRecommendation> {
  return client
    .GET('/admin/card-tags/recommendations/{recommendation_id}', {
      params: { path: { recommendation_id: recommendationId } },
    })
    .then(unwrap);
}

export function approveTaggingRecommendation(
  recommendationId: string,
): Promise<TaggingRecommendation> {
  return client
    .POST('/admin/card-tags/recommendations/{recommendation_id}/approve', {
      params: { path: { recommendation_id: recommendationId } },
    })
    .then(unwrap);
}

export function rejectTaggingRecommendation(
  recommendationId: string,
  reviewNote?: string,
): Promise<TaggingRecommendation> {
  const note = reviewNote?.trim();
  const body: TaggingReviewRequest | undefined = note ? { review_note: note } : undefined;
  return client
    .POST('/admin/card-tags/recommendations/{recommendation_id}/reject', {
      params: { path: { recommendation_id: recommendationId } },
      body,
    })
    .then(unwrap);
}

export interface ListTaggingVocabularyGapsOptions {
  runId?: string;
  oracleId?: string;
  pageSize?: number;
  pageNumber?: number;
}

export function listTaggingVocabularyGaps(
  options: ListTaggingVocabularyGapsOptions = {},
): Promise<TaggingVocabularyGapListResponse> {
  return client
    .GET('/admin/card-tags/vocabulary-gaps', {
      params: {
        query: {
          run_id: options.runId,
          oracle_id: options.oracleId,
          pagesize: options.pageSize,
          pagenumber: options.pageNumber,
        },
      },
    })
    .then(unwrap);
}
