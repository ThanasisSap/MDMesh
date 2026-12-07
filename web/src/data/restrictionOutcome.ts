/** The agent keeps this rule and reapplies it when the package is installed. */
export function isProtectedMissingApp(key: string, value: string): boolean {
  return key.startsWith('appRestrictions.') && key.length > 'appRestrictions.'.length && value === 'deferred: Not installed';
}
