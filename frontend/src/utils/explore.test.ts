import { describe, expect, it } from 'vitest';
import {
  countActiveFilters,
  normalizeColors,
  parseExploreState,
  parseScrollSnapshot,
  removeColor,
  toSearchOptions,
  writeExploreState,
} from './explore';

function parse(query: string) {
  return parseExploreState(new URLSearchParams(query));
}

describe('parseExploreState', () => {
  it('falls back to the defaults on an empty URL', () => {
    expect(parse('')).toEqual({
      name: '',
      type: '',
      rarity: '',
      colors: '',
      cmcMin: '',
      cmcMax: '',
      setId: '',
      formatId: '',
      textContains: '',
      keywords: '',
      sortBy: 'name',
      sortOrder: 'asc',
      page: 0,
      pageSize: 20,
      view: 'grid',
      filtersOpen: false,
    });
  });

  it('reads every supported parameter', () => {
    const state = parse(
      'name=bolt&type=Instant&rarity=rare&colors=WU&cmc_min=1&cmc_max=5' +
        '&set_id=3&format_id=2&text_contains=draw&keywords=flying' +
        '&sort_by=cmc&sort_order=desc&pagenumber=2&pagesize=40&view=list&filters=open',
    );

    expect(state.name).toBe('bolt');
    expect(state.type).toBe('Instant');
    expect(state.rarity).toBe('rare');
    expect(state.colors).toBe('WU');
    expect(state.cmcMin).toBe('1');
    expect(state.cmcMax).toBe('5');
    expect(state.setId).toBe('3');
    expect(state.formatId).toBe('2');
    expect(state.textContains).toBe('draw');
    expect(state.keywords).toBe('flying');
    expect(state.sortBy).toBe('cmc');
    expect(state.sortOrder).toBe('desc');
    expect(state.page).toBe(2);
    expect(state.pageSize).toBe(40);
    expect(state.view).toBe('list');
    expect(state.filtersOpen).toBe(true);
  });

  it('keeps the legacy `set` alias', () => {
    expect(parse('set=17').setId).toBe('17');
    expect(parse('set_id=9&set=17').setId).toBe('9');
  });

  it('normalises colours and ignores invalid values', () => {
    const state = parse(
      'colors=gubwxr&rarity=legendary&cmc_min=21&cmc_max=-1' +
        '&set_id=nope&format_id=0&sort_by=set&sort_order=sideways' +
        '&pagenumber=-3&pagesize=33&view=table',
    );

    expect(state.colors).toBe('WUBRG');
    expect(state.rarity).toBe('');
    expect(state.cmcMin).toBe('');
    expect(state.cmcMax).toBe('');
    expect(state.setId).toBe('');
    expect(state.formatId).toBe('');
    expect(state.sortBy).toBe('name');
    expect(state.sortOrder).toBe('asc');
    expect(state.page).toBe(0);
    expect(state.pageSize).toBe(20);
    expect(state.view).toBe('grid');
  });
});

describe('writeExploreState', () => {
  it('omits the defaults', () => {
    const params = writeExploreState(parse(''));
    expect(params.toString()).toBe('');
  });

  it('writes the API names and round-trips through the reader', () => {
    const state = parse(
      'name=bolt&type=Instant&rarity=rare&colors=WU&cmc_min=1&cmc_max=5' +
        '&set_id=3&format_id=2&text_contains=draw&keywords=flying' +
        '&sort_by=toughness&sort_order=desc&pagenumber=2&pagesize=60&view=list&filters=open',
    );
    const params = writeExploreState(state);

    expect(params.get('set_id')).toBe('3');
    expect(params.get('format_id')).toBe('2');
    expect(params.get('text_contains')).toBe('draw');
    expect(params.get('sort_by')).toBe('toughness');
    expect(params.get('sort_order')).toBe('desc');
    expect(params.get('pagenumber')).toBe('2');
    expect(params.get('pagesize')).toBe('60');
    expect(params.get('view')).toBe('list');
    expect(params.get('filters')).toBe('open');
    expect(params.get('unique')).toBeNull();

    expect(parseExploreState(params)).toEqual(state);
  });

  it('drops an empty colour filter', () => {
    const params = writeExploreState({ ...parse(''), colors: 'XYZ' });
    expect(params.get('colors')).toBeNull();
  });
});

describe('toSearchOptions', () => {
  it('always asks for unique rows and keeps empty filters out', () => {
    const options = toSearchOptions(parse('name=bolt'));

    expect(options).toEqual({
      name: 'bolt',
      type: undefined,
      rarity: undefined,
      colors: undefined,
      colorsMatch: undefined,
      cmcMin: undefined,
      cmcMax: undefined,
      setId: undefined,
      formatId: undefined,
      textContains: undefined,
      keywords: undefined,
      sortBy: undefined,
      sortOrder: undefined,
      unique: true,
      pageSize: 20,
      pageNumber: 0,
    });
  });

  it('loosens colour matching only when colours are selected', () => {
    expect(toSearchOptions(parse('colors=WU')).colorsMatch).toBe('within');
    expect(toSearchOptions(parse('colors=WU')).colors).toBe('WU');
    expect(toSearchOptions(parse('')).colorsMatch).toBeUndefined();
  });

  it('maps the numeric filters and the non-default sort', () => {
    const options = toSearchOptions(
      parse('cmc_min=1&cmc_max=4&set_id=8&format_id=2&sort_by=power&sort_order=desc&pagenumber=3&pagesize=40'),
    );

    expect(options.cmcMin).toBe(1);
    expect(options.cmcMax).toBe(4);
    expect(options.setId).toBe(8);
    expect(options.formatId).toBe(2);
    expect(options.sortBy).toBe('power');
    expect(options.sortOrder).toBe('desc');
    expect(options.pageSize).toBe(40);
    expect(options.pageNumber).toBe(3);
  });
});

describe('active filter helpers', () => {
  it('counts fields, not individual colours', () => {
    expect(countActiveFilters(parse(''))).toBe(0);
    expect(countActiveFilters(parse('colors=WU'))).toBe(1);
    expect(countActiveFilters(parse('cmc_min=1&cmc_max=5'))).toBe(1);
    expect(
      countActiveFilters(parse('name=bolt&type=Instant&rarity=rare&colors=WU&cmc_max=5&set_id=1&format_id=2&text_contains=x&keywords=y')),
    ).toBe(9);
    expect(countActiveFilters(parse('sort_by=cmc&view=list&pagesize=40'))).toBe(0);
  });

  it('normalises and removes one colour at a time', () => {
    expect(normalizeColors('ugw')).toBe('WUG');
    expect(normalizeColors('wwu')).toBe('WU');
    expect(removeColor('WUBRG', 'U')).toBe('WBRG');
    expect(removeColor('WU', 'R')).toBe('WU');
  });
});

describe('parseScrollSnapshot', () => {
  it('accepts a well-formed snapshot', () => {
    expect(parseScrollSnapshot('{"url":"/explore?name=bolt","y":240}')).toEqual({
      url: '/explore?name=bolt',
      y: 240,
    });
  });

  it('rejects missing, malformed and negative values', () => {
    expect(parseScrollSnapshot(null)).toBeNull();
    expect(parseScrollSnapshot('not json')).toBeNull();
    expect(parseScrollSnapshot('{"url":"/explore"}')).toBeNull();
    expect(parseScrollSnapshot('{"url":"/explore","y":-1}')).toBeNull();
    expect(parseScrollSnapshot('{"url":7,"y":10}')).toBeNull();
  });
});
