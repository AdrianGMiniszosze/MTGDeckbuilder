import { describe, expect, it } from 'vitest';
import {
  canHavePartner,
  isBackground,
  isCompatiblePartner,
  needsPartner,
  partnerWithName,
  type CommanderCandidate,
} from './commanderPairing';

function card(
  id: number,
  name: string,
  typeLine: string,
  cardText = '',
): CommanderCandidate {
  return { id, name, typeLine, cardText };
}

const krenko = card(
  1,
  'Krenko, Mob Boss',
  'Legendary Creature — Goblin Warrior',
  'Partner (You can have two commanders if both have partner.)',
);
const anotherPartner = card(
  2,
  'Sakashima of a Thousand Faces',
  'Legendary Creature — Human Rogue',
  'Partner (You can have two commanders if both have partner.)',
);
const ordinaryLegend = card(
  3,
  'Krenko, Tin Street Kingpin',
  'Legendary Creature — Goblin',
  'Whenever Krenko attacks, create a number of 1/1 red Goblin creature tokens.',
);
const background = card(
  4,
  'Raised by Giants',
  'Legendary Enchantment — Background',
  'Commander creatures you own have base power and toughness 10/10.',
);
const chooseBackground = card(
  5,
  'Gut, True Soul Zealot',
  'Legendary Creature — Goblin Shaman',
  'Choose a Background (You can have a Background as a second commander.)',
);
const friend = card(
  6,
  'The Third Doctor',
  'Legendary Creature — Time Lord Doctor',
  "Doctor's companion (You can have two commanders if the other is the Doctor.)",
);
const doctor = card(
  7,
  'The Tenth Doctor',
  'Legendary Creature — Time Lord Doctor',
  'Doctor’s companion',
);
const partnerWith = card(
  8,
  'Krav, the Unredeemed',
  'Legendary Creature — Demon',
  'Partner with Regna, the Redeemer (When this creature enters, target player may put Regna into their hand.)',
);
const partnerTarget = card(
  9,
  'Regna, the Redeemer',
  'Legendary Creature — Angel',
  'Partner with Krav, the Unredeemed',
);

describe('commander pairing', () => {
  it('pairs two generic partner commanders', () => {
    expect(canHavePartner(krenko)).toBe(true);
    expect(isCompatiblePartner(krenko, anotherPartner)).toBe(true);
    expect(isCompatiblePartner(anotherPartner, krenko)).toBe(true);
  });

  it('rejects a normal legendary as a second commander', () => {
    expect(canHavePartner(ordinaryLegend)).toBe(false);
    expect(isCompatiblePartner(ordinaryLegend, anotherPartner)).toBe(false);
    expect(isCompatiblePartner(krenko, ordinaryLegend)).toBe(false);
  });

  it('pairs a Background only with a Choose a Background commander', () => {
    expect(isBackground(background)).toBe(true);
    expect(needsPartner(background)).toBe(true);
    expect(isCompatiblePartner(background, chooseBackground)).toBe(true);
    expect(isCompatiblePartner(chooseBackground, background)).toBe(true);
    expect(isCompatiblePartner(background, krenko)).toBe(false);
  });

  it('pairs Doctor companions with a Doctor', () => {
    expect(isCompatiblePartner(friend, doctor)).toBe(true);
    expect(isCompatiblePartner(doctor, friend)).toBe(true);
    expect(isCompatiblePartner(friend, ordinaryLegend)).toBe(false);
  });

  it('requires both Partner with names to match', () => {
    expect(partnerWithName(partnerWith)).toBe('Regna, the Redeemer');
    expect(isCompatiblePartner(partnerWith, partnerTarget)).toBe(true);
    expect(isCompatiblePartner(partnerWith, anotherPartner)).toBe(false);
  });
});
