/**
 * Chains with more than one branch on the site. Branches share the chain's exact name, so a
 * place page can list the others. `complete` says whether we have every branch: only when the
 * list came from the brand's own store finder; otherwise from OpenStreetMap, which misses some.
 */
export interface Chain {
  /** The brand's own list of its Coimbatore branches, when we could read it. */
  storeList?: string;
  complete: boolean;
  checkedOn?: string;
}

export const CHAINS: Record<string, Chain> = {
  KFC: { storeList: "https://restaurants.kfc.co.in/location/tamil-nadu/coimbatore", complete: true, checkedOn: "21 December 2026" },
  "Domino’s Pizza": { storeList: "https://www.dominos.co.in/store-location/coimbatore", complete: false },
  "Starbucks Coffee": { storeList: "https://www.starbucks.in/store-locator", complete: false },
};

export function chainNote(name: string, count: number): string {
  const chain = CHAINS[name];
  if (chain?.complete) {
    return `All ${count} branches on ${name}'s own store list for Coimbatore, read on ${chain.checkedOn}.`;
  }
  return `The ${count} branches we know of, from OpenStreetMap. There may be more: check ${name}'s own app or website.`;
}
