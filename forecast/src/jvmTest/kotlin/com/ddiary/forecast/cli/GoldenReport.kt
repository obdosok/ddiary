package com.ddiary.forecast.cli

/**
 * The report of the six-day synthetic run (isf 50, carb factor 4, 2 test days) as it was before the curve flags,
 * with meal absorption version 3 (T08.36, spec 0011 Behavior 14).
 */
internal val GOLDEN_REPORT_BODY: String = """
Cases: built 576, skipped origins 0, train 384, test 192
Days: train 4.0, test 2.0

== Test set, population band
Evaluated 192, skipped 0
[ALL]
  30 min: n=191 bias=22.5 mae=26.4 rmse=41.5 p10=-7.9 p90=76.3 baselineRmse=11.4 betterThanBaseline=false bandCoverage=70.2 %
  60 min: n=189 bias=59.5 mae=73.1 rmse=108.2 p10=-29.2 p90=199.1 baselineRmse=22.6 betterThanBaseline=false bandCoverage=66.1 %
  90 min: n=187 bias=92.3 mae=112.6 rmse=166.0 p10=-41.7 p90=308.7 baselineRmse=33.2 betterThanBaseline=false bandCoverage=64.7 %
  120 min: n=185 bias=126.7 mae=153.7 rmse=225.5 p10=-55.1 p90=422.9 baselineRmse=43.1 betterThanBaseline=false bandCoverage=55.7 %
  150 min: n=183 bias=148.1 mae=181.6 rmse=260.2 p10=-65.9 p90=453.2 baselineRmse=52.1 betterThanBaseline=false bandCoverage=48.6 %
  180 min: n=181 bias=157.9 mae=197.5 rmse=275.9 p10=-76.1 p90=487.0 baselineRmse=60.0 betterThanBaseline=false bandCoverage=47.5 %
  210 min: n=179 bias=162.8 mae=207.8 rmse=284.0 p10=-84.1 p90=494.0 baselineRmse=66.4 betterThanBaseline=false bandCoverage=45.8 %
  240 min: n=177 bias=165.5 mae=214.4 rmse=288.3 p10=-89.3 p90=494.0 baselineRmse=71.3 betterThanBaseline=false bandCoverage=44.6 %
[SLOW]
  30 min: n=34 bias=48.9 mae=48.9 rmse=52.7 p10=23.6 p90=71.2 baselineRmse=12.1 betterThanBaseline=false bandCoverage=26.5 %
  60 min: n=34 bias=139.7 mae=139.7 rmse=147.0 p10=75.4 p90=182.7 baselineRmse=23.4 betterThanBaseline=false bandCoverage=5.9 %
  90 min: n=34 bias=220.9 mae=220.9 rmse=229.8 p10=129.1 p90=274.2 baselineRmse=33.8 betterThanBaseline=false bandCoverage=0.0 %
  120 min: n=34 bias=307.5 mae=307.5 rmse=317.4 p10=191.2 p90=377.8 baselineRmse=42.7 betterThanBaseline=false bandCoverage=0.0 %
  150 min: n=34 bias=385.0 mae=385.0 rmse=392.9 p10=264.4 p90=452.8 baselineRmse=50.4 betterThanBaseline=false bandCoverage=0.0 %
  180 min: n=34 bias=429.6 mae=429.6 rmse=434.2 p10=347.1 p90=497.7 baselineRmse=56.7 betterThanBaseline=false bandCoverage=0.0 %
  210 min: n=34 bias=447.1 mae=447.1 rmse=449.3 p10=410.3 p90=503.5 baselineRmse=61.7 betterThanBaseline=false bandCoverage=0.0 %
  240 min: n=34 bias=451.3 mae=451.3 rmse=452.6 p10=411.6 p90=498.2 baselineRmse=65.6 betterThanBaseline=false bandCoverage=0.0 %
[FAST]
[NO_MEAL]
  30 min: n=157 bias=16.8 mae=21.5 rmse=38.7 p10=-8.2 p90=81.4 baselineRmse=11.3 betterThanBaseline=false bandCoverage=79.6 %
  60 min: n=155 bias=41.9 mae=58.4 rmse=97.6 p10=-29.3 p90=209.8 baselineRmse=22.4 betterThanBaseline=false bandCoverage=79.4 %
  90 min: n=153 bias=63.7 mae=88.6 rmse=148.1 p10=-42.4 p90=324.0 baselineRmse=33.1 betterThanBaseline=false bandCoverage=79.1 %
  120 min: n=151 bias=85.9 mae=119.1 rmse=199.0 p10=-55.2 p90=436.7 baselineRmse=43.2 betterThanBaseline=false bandCoverage=68.2 %
  150 min: n=149 bias=94.1 mae=135.2 rmse=219.0 p10=-67.3 p90=456.6 baselineRmse=52.5 betterThanBaseline=false bandCoverage=59.7 %
  180 min: n=147 bias=95.0 mae=143.8 rmse=223.8 p10=-78.1 p90=474.2 baselineRmse=60.7 betterThanBaseline=false bandCoverage=58.5 %
  210 min: n=145 bias=96.2 mae=151.7 rmse=228.6 p10=-89.1 p90=483.8 baselineRmse=67.5 betterThanBaseline=false bandCoverage=56.6 %
  240 min: n=143 bias=97.6 mae=158.1 rmse=232.8 p10=-94.9 p90=485.4 baselineRmse=72.5 betterThanBaseline=false bandCoverage=55.2 %
Predictive low, bound 70 mg/dL
Events 0, detected 0, recall n/a
Alerts 0, false alerts 0, per day 0.00
Meets release gate: false

== Personal band from the train set
band-personal v1
  0 min: low 0.0, high 0.0
  30 min: low -88.6, high 7.9
  60 min: low -218.0, high 29.2
  90 min: low -328.2, high 41.7
  120 min: low -434.4, high 55.1
  150 min: low -489.8, high 65.9
  180 min: low -494.0, high 75.9
  210 min: low -498.2, high 83.9
  240 min: low -500.0, high 89.2

== Test set, personal band (out of sample)
Evaluated 192, skipped 0
[ALL]
  30 min: n=191 bias=22.5 mae=26.4 rmse=41.5 p10=-7.9 p90=76.3 baselineRmse=11.4 betterThanBaseline=false bandCoverage=83.2 %
  60 min: n=189 bias=59.5 mae=73.1 rmse=108.2 p10=-29.2 p90=199.1 baselineRmse=22.6 betterThanBaseline=false bandCoverage=82.5 %
  90 min: n=187 bias=92.3 mae=112.6 rmse=166.0 p10=-41.7 p90=308.7 baselineRmse=33.2 betterThanBaseline=false bandCoverage=82.4 %
  120 min: n=185 bias=126.7 mae=153.7 rmse=225.5 p10=-55.1 p90=422.9 baselineRmse=43.1 betterThanBaseline=false bandCoverage=81.6 %
  150 min: n=183 bias=148.1 mae=181.6 rmse=260.2 p10=-65.9 p90=453.2 baselineRmse=52.1 betterThanBaseline=false bandCoverage=84.2 %
  180 min: n=181 bias=157.9 mae=197.5 rmse=275.9 p10=-76.1 p90=487.0 baselineRmse=60.0 betterThanBaseline=false bandCoverage=83.4 %
  210 min: n=179 bias=162.8 mae=207.8 rmse=284.0 p10=-84.1 p90=494.0 baselineRmse=66.4 betterThanBaseline=false bandCoverage=83.2 %
  240 min: n=177 bias=165.5 mae=214.4 rmse=288.3 p10=-89.3 p90=494.0 baselineRmse=71.3 betterThanBaseline=false bandCoverage=83.6 %
[SLOW]
  30 min: n=34 bias=48.9 mae=48.9 rmse=52.7 p10=23.6 p90=71.2 baselineRmse=12.1 betterThanBaseline=false bandCoverage=100.0 %
  60 min: n=34 bias=139.7 mae=139.7 rmse=147.0 p10=75.4 p90=182.7 baselineRmse=23.4 betterThanBaseline=false bandCoverage=100.0 %
  90 min: n=34 bias=220.9 mae=220.9 rmse=229.8 p10=129.1 p90=274.2 baselineRmse=33.8 betterThanBaseline=false bandCoverage=100.0 %
  120 min: n=34 bias=307.5 mae=307.5 rmse=317.4 p10=191.2 p90=377.8 baselineRmse=42.7 betterThanBaseline=false bandCoverage=100.0 %
  150 min: n=34 bias=385.0 mae=385.0 rmse=392.9 p10=264.4 p90=452.8 baselineRmse=50.4 betterThanBaseline=false bandCoverage=100.0 %
  180 min: n=34 bias=429.6 mae=429.6 rmse=434.2 p10=347.1 p90=497.7 baselineRmse=56.7 betterThanBaseline=false bandCoverage=100.0 %
  210 min: n=34 bias=447.1 mae=447.1 rmse=449.3 p10=410.3 p90=503.5 baselineRmse=61.7 betterThanBaseline=false bandCoverage=100.0 %
  240 min: n=34 bias=451.3 mae=451.3 rmse=452.6 p10=411.6 p90=498.2 baselineRmse=65.6 betterThanBaseline=false bandCoverage=100.0 %
[FAST]
[NO_MEAL]
  30 min: n=157 bias=16.8 mae=21.5 rmse=38.7 p10=-8.2 p90=81.4 baselineRmse=11.3 betterThanBaseline=false bandCoverage=79.6 %
  60 min: n=155 bias=41.9 mae=58.4 rmse=97.6 p10=-29.3 p90=209.8 baselineRmse=22.4 betterThanBaseline=false bandCoverage=78.7 %
  90 min: n=153 bias=63.7 mae=88.6 rmse=148.1 p10=-42.4 p90=324.0 baselineRmse=33.1 betterThanBaseline=false bandCoverage=78.4 %
  120 min: n=151 bias=85.9 mae=119.1 rmse=199.0 p10=-55.2 p90=436.7 baselineRmse=43.2 betterThanBaseline=false bandCoverage=77.5 %
  150 min: n=149 bias=94.1 mae=135.2 rmse=219.0 p10=-67.3 p90=456.6 baselineRmse=52.5 betterThanBaseline=false bandCoverage=80.5 %
  180 min: n=147 bias=95.0 mae=143.8 rmse=223.8 p10=-78.1 p90=474.2 baselineRmse=60.7 betterThanBaseline=false bandCoverage=79.6 %
  210 min: n=145 bias=96.2 mae=151.7 rmse=228.6 p10=-89.1 p90=483.8 baselineRmse=67.5 betterThanBaseline=false bandCoverage=79.3 %
  240 min: n=143 bias=97.6 mae=158.1 rmse=232.8 p10=-94.9 p90=485.4 baselineRmse=72.5 betterThanBaseline=false bandCoverage=79.7 %
Predictive low, bound 70 mg/dL
Events 0, detected 0, recall n/a
Alerts 0, false alerts 0, per day 0.00
Meets release gate: false
""".trimStart('\n')
