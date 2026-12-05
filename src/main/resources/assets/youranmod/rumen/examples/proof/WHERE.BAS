10 REM WHERE: a location proof from the locator module (ports &54-&57)
20 INPUT "Site",S$
30 INPUT "Nonce",N$
40 A$=S$+" "+N$
50 FOR I%=1 TO LEN A$:PUT &55,ASC MID$(A$,I%):NEXT
60 PUT &54,1
70 IF GET(&57) THEN PRINT "Error ";GET(&57):END
80 PRINT "Waiting for the player to agree..."
90 REPEAT ST%=GET(&54):UNTIL ST% AND 6
100 IF ST% AND 4 THEN PUT &54,2:PRINT "No proof, reason ";GET(&56):END
110 PUT &54,2
120 REPEAT
130   C%=GET(&55)
140   IF C%=10 THEN PRINT ELSE VDU C%
150 UNTIL (GET(&54) AND 16)=0
