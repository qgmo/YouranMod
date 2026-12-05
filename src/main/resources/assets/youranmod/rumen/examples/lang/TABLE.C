/* TABLE.C - a small multiplication table: BUILD TABLE */
#include "stdio.h"

/* print n right-aligned in 4 columns */
pnum(n) int n; {
  if (n < 10) printf("   %d", n);
  else printf("  %d", n);
}

main()
{
  int i, j;
  for (i = 1; i <= 5; i++) {
    for (j = 1; j <= 5; j++) pnum(i * j);
    printf("\n");
  }
}
