package com.ddiary.forecast.cli

/**
 * The report of the six-day synthetic run (isf 50, carb factor 4, 2 test days) as it was before the curve flags,
 * with the meal absorption policy of T08.29 (spec 0011 Behavior 12).
 */
internal val GOLDEN_REPORT_BODY: String = """
Cases: built 576, skipped origins 0, train 384, test 192
Days: train 4.0, test 2.0

== Test set, population band
Evaluated 192, skipped 0
[ALL]
  30 min: n=191 bias=99.5 mae=103.6 rmse=200.4 p10=-7.9 p90=416.0 baselineRmse=11.4 betterThanBaseline=false bandCoverage=73.8 %
  60 min: n=189 bias=121.3 mae=136.2 rmse=238.3 p10=-29.2 p90=472.6 baselineRmse=22.6 betterThanBaseline=false bandCoverage=73.5 %
  90 min: n=187 bias=122.2 mae=144.1 rmse=240.5 p10=-41.7 p90=474.2 baselineRmse=33.2 betterThanBaseline=false bandCoverage=73.3 %
  120 min: n=185 bias=122.4 mae=151.0 rmse=241.8 p10=-55.1 p90=471.0 baselineRmse=43.1 betterThanBaseline=false bandCoverage=63.8 %
  150 min: n=183 bias=122.7 mae=157.4 rmse=243.4 p10=-65.9 p90=471.0 baselineRmse=52.1 betterThanBaseline=false bandCoverage=56.8 %
  180 min: n=181 bias=123.1 mae=163.6 rmse=245.5 p10=-76.1 p90=471.0 baselineRmse=60.0 betterThanBaseline=false bandCoverage=56.4 %
  210 min: n=179 bias=123.9 mae=169.5 rmse=247.9 p10=-84.1 p90=472.6 baselineRmse=66.4 betterThanBaseline=false bandCoverage=54.7 %
  240 min: n=177 bias=125.0 mae=174.6 rmse=250.4 p10=-89.3 p90=474.2 baselineRmse=71.3 betterThanBaseline=false bandCoverage=53.7 %
[SLOW]
  30 min: n=34 bias=397.2 mae=397.2 rmse=410.6 p10=225.8 p90=497.6 baselineRmse=12.1 betterThanBaseline=false bandCoverage=0.0 %
  60 min: n=34 bias=466.2 mae=466.2 rmse=467.9 p10=411.6 p90=513.0 baselineRmse=23.4 betterThanBaseline=false bandCoverage=0.0 %
  90 min: n=34 bias=466.6 mae=466.6 rmse=468.3 p10=413.0 p90=513.0 baselineRmse=33.8 betterThanBaseline=false bandCoverage=0.0 %
  120 min: n=34 bias=463.0 mae=463.0 rmse=464.7 p10=413.0 p90=513.0 baselineRmse=42.7 betterThanBaseline=false bandCoverage=0.0 %
  150 min: n=34 bias=459.4 mae=459.4 rmse=461.0 p10=413.0 p90=513.0 baselineRmse=50.4 betterThanBaseline=false bandCoverage=0.0 %
  180 min: n=34 bias=456.1 mae=456.1 rmse=457.6 p10=413.0 p90=513.0 baselineRmse=56.7 betterThanBaseline=false bandCoverage=0.0 %
  210 min: n=34 bias=453.4 mae=453.4 rmse=454.8 p10=413.0 p90=508.5 baselineRmse=61.7 betterThanBaseline=false bandCoverage=0.0 %
  240 min: n=34 bias=451.7 mae=451.7 rmse=452.9 p10=413.0 p90=498.2 baselineRmse=65.6 betterThanBaseline=false bandCoverage=0.0 %
[FAST]
[NO_MEAL]
  30 min: n=157 bias=35.0 mae=40.1 rmse=111.0 p10=-8.2 p90=111.7 baselineRmse=11.3 betterThanBaseline=false bandCoverage=89.8 %
  60 min: n=155 bias=45.7 mae=63.8 rmse=145.7 p10=-29.3 p90=262.4 baselineRmse=22.4 betterThanBaseline=false bandCoverage=89.7 %
  90 min: n=153 bias=45.7 mae=72.4 rmse=148.1 p10=-42.4 p90=346.4 baselineRmse=33.1 betterThanBaseline=false bandCoverage=89.5 %
  120 min: n=151 bias=45.7 mae=80.7 rmse=151.6 p10=-55.2 p90=413.0 baselineRmse=43.2 betterThanBaseline=false bandCoverage=78.1 %
  150 min: n=149 bias=45.8 mae=88.5 rmse=155.9 p10=-67.3 p90=410.2 baselineRmse=52.5 betterThanBaseline=false bandCoverage=69.8 %
  180 min: n=147 bias=46.2 mae=96.0 rmse=160.6 p10=-78.1 p90=410.4 baselineRmse=60.7 betterThanBaseline=false bandCoverage=69.4 %
  210 min: n=145 bias=46.6 mae=102.9 rmse=165.4 p10=-89.1 p90=410.6 baselineRmse=67.5 betterThanBaseline=false bandCoverage=67.6 %
  240 min: n=143 bias=47.4 mae=108.8 rmse=169.8 p10=-94.9 p90=410.8 baselineRmse=72.5 betterThanBaseline=false bandCoverage=66.4 %
Predictive low, bound 70 mg/dL
Events 0, detected 0, recall n/a
Alerts 0, false alerts 0, per day 0.00
Meets release gate: false

== Personal band from the train set
band-personal v1
  0 min: low 0.0, high 0.0
  30 min: low -416.0, high 8.2
  60 min: low -463.0, high 29.3
  90 min: low -471.0, high 42.4
  120 min: low -471.0, high 55.2
  150 min: low -479.0, high 66.3
  180 min: low -479.0, high 76.1
  210 min: low -479.0, high 84.1
  240 min: low -487.0, high 89.3

== Test set, personal band (out of sample)
Evaluated 192, skipped 0
[ALL]
  30 min: n=191 bias=99.5 mae=103.6 rmse=200.4 p10=-7.9 p90=416.0 baselineRmse=11.4 betterThanBaseline=false bandCoverage=91.6 %
  60 min: n=189 bias=121.3 mae=136.2 rmse=238.3 p10=-29.2 p90=472.6 baselineRmse=22.6 betterThanBaseline=false bandCoverage=90.5 %
  90 min: n=187 bias=122.2 mae=144.1 rmse=240.5 p10=-41.7 p90=474.2 baselineRmse=33.2 betterThanBaseline=false bandCoverage=91.4 %
  120 min: n=185 bias=122.4 mae=151.0 rmse=241.8 p10=-55.1 p90=471.0 baselineRmse=43.1 betterThanBaseline=false bandCoverage=90.3 %
  150 min: n=183 bias=122.7 mae=157.4 rmse=243.4 p10=-65.9 p90=471.0 baselineRmse=52.1 betterThanBaseline=false bandCoverage=89.6 %
  180 min: n=181 bias=123.1 mae=163.6 rmse=245.5 p10=-76.1 p90=471.0 baselineRmse=60.0 betterThanBaseline=false bandCoverage=88.4 %
  210 min: n=179 bias=123.9 mae=169.5 rmse=247.9 p10=-84.1 p90=472.6 baselineRmse=66.4 betterThanBaseline=false bandCoverage=86.6 %
  240 min: n=177 bias=125.0 mae=174.6 rmse=250.4 p10=-89.3 p90=474.2 baselineRmse=71.3 betterThanBaseline=false bandCoverage=85.9 %
[SLOW]
  30 min: n=34 bias=397.2 mae=397.2 rmse=410.6 p10=225.8 p90=497.6 baselineRmse=12.1 betterThanBaseline=false bandCoverage=100.0 %
  60 min: n=34 bias=466.2 mae=466.2 rmse=467.9 p10=411.6 p90=513.0 baselineRmse=23.4 betterThanBaseline=false bandCoverage=100.0 %
  90 min: n=34 bias=466.6 mae=466.6 rmse=468.3 p10=413.0 p90=513.0 baselineRmse=33.8 betterThanBaseline=false bandCoverage=100.0 %
  120 min: n=34 bias=463.0 mae=463.0 rmse=464.7 p10=413.0 p90=513.0 baselineRmse=42.7 betterThanBaseline=false bandCoverage=100.0 %
  150 min: n=34 bias=459.4 mae=459.4 rmse=461.0 p10=413.0 p90=513.0 baselineRmse=50.4 betterThanBaseline=false bandCoverage=100.0 %
  180 min: n=34 bias=456.1 mae=456.1 rmse=457.6 p10=413.0 p90=513.0 baselineRmse=56.7 betterThanBaseline=false bandCoverage=100.0 %
  210 min: n=34 bias=453.4 mae=453.4 rmse=454.8 p10=413.0 p90=508.5 baselineRmse=61.7 betterThanBaseline=false bandCoverage=100.0 %
  240 min: n=34 bias=451.7 mae=451.7 rmse=452.9 p10=413.0 p90=498.2 baselineRmse=65.6 betterThanBaseline=false bandCoverage=100.0 %
[FAST]
[NO_MEAL]
  30 min: n=157 bias=35.0 mae=40.1 rmse=111.0 p10=-8.2 p90=111.7 baselineRmse=11.3 betterThanBaseline=false bandCoverage=89.8 %
  60 min: n=155 bias=45.7 mae=63.8 rmse=145.7 p10=-29.3 p90=262.4 baselineRmse=22.4 betterThanBaseline=false bandCoverage=88.4 %
  90 min: n=153 bias=45.7 mae=72.4 rmse=148.1 p10=-42.4 p90=346.4 baselineRmse=33.1 betterThanBaseline=false bandCoverage=89.5 %
  120 min: n=151 bias=45.7 mae=80.7 rmse=151.6 p10=-55.2 p90=413.0 baselineRmse=43.2 betterThanBaseline=false bandCoverage=88.1 %
  150 min: n=149 bias=45.8 mae=88.5 rmse=155.9 p10=-67.3 p90=410.2 baselineRmse=52.5 betterThanBaseline=false bandCoverage=87.2 %
  180 min: n=147 bias=46.2 mae=96.0 rmse=160.6 p10=-78.1 p90=410.4 baselineRmse=60.7 betterThanBaseline=false bandCoverage=85.7 %
  210 min: n=145 bias=46.6 mae=102.9 rmse=165.4 p10=-89.1 p90=410.6 baselineRmse=67.5 betterThanBaseline=false bandCoverage=83.4 %
  240 min: n=143 bias=47.4 mae=108.8 rmse=169.8 p10=-94.9 p90=410.8 baselineRmse=72.5 betterThanBaseline=false bandCoverage=82.5 %
Predictive low, bound 70 mg/dL
Events 0, detected 0, recall n/a
Alerts 0, false alerts 0, per day 0.00
Meets release gate: false
""".trimStart('\n')
