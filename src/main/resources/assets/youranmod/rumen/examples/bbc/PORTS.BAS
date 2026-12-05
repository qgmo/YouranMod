10 PRINT "Port &7C: ";GET(&7C) AND 1;" (1 = has a disk)"
20 PRINT "Port &7A: &";~GET(&7A);" (top of memory)"
30 PRINT "中文显示开着"
40 PUT &75,0
50 PRINT "中文显示关了"
60 PUT &75,1
70 PRINT "又开了"
