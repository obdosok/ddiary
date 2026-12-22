package com.ddiary.forecast.cli

/**
 * The report of the six-day synthetic run (isf 50, carb factor 4, 2 test days) as it was before the curve flags,
 * with meal absorption version 3 (T08.36, spec 0011 Behavior 14) and the forecast inertia of T09.18.
 */
internal val GOLDEN_REPORT_BODY: String = """
Cases: built 576, skipped origins 0, train 384, test 192
Days: train 4.0, test 2.0

== Test set, population band
Evaluated 192, skipped 0
[ALL]
  30 min: n=191 bias=16.9 mae=21.1 rmse=31.2 p10=-9.0 p90=57.9 baselineRmse=11.4 betterThanBaseline=false bandCoverage=70.7 %
  60 min: n=189 bias=47.7 mae=58.9 rmse=86.5 p10=-22.8 p90=160.3 baselineRmse=22.6 betterThanBaseline=false bandCoverage=66.1 %
  90 min: n=187 bias=80.3 mae=98.6 rmse=144.3 p10=-36.9 p90=269.4 baselineRmse=33.2 betterThanBaseline=false bandCoverage=64.7 %
  120 min: n=185 bias=114.7 mae=140.0 rmse=204.1 p10=-49.1 p90=384.3 baselineRmse=43.1 betterThanBaseline=false bandCoverage=64.3 %
  150 min: n=183 bias=143.8 mae=175.9 rmse=252.9 p10=-59.9 p90=439.0 baselineRmse=52.1 betterThanBaseline=false bandCoverage=51.4 %
  180 min: n=181 bias=156.9 mae=195.5 rmse=273.9 p10=-75.9 p90=484.2 baselineRmse=60.0 betterThanBaseline=false bandCoverage=50.3 %
  210 min: n=179 bias=162.7 mae=207.0 rmse=283.6 p10=-84.9 p90=494.0 baselineRmse=66.4 betterThanBaseline=false bandCoverage=49.2 %
  240 min: n=177 bias=165.5 mae=214.2 rmse=288.2 p10=-91.0 p90=494.0 baselineRmse=71.3 betterThanBaseline=false bandCoverage=48.0 %
[SLOW]
  30 min: n=34 bias=38.9 mae=38.9 rmse=41.4 p10=19.4 p90=52.0 baselineRmse=12.1 betterThanBaseline=false bandCoverage=29.4 %
  60 min: n=34 bias=113.2 mae=113.2 rmse=118.5 p10=62.6 p90=143.4 baselineRmse=23.4 betterThanBaseline=false bandCoverage=5.9 %
  90 min: n=34 bias=194.3 mae=194.3 rmse=201.4 p10=115.7 p90=240.0 baselineRmse=33.8 betterThanBaseline=false bandCoverage=0.0 %
  120 min: n=34 bias=281.0 mae=281.0 rmse=289.2 p10=177.8 p90=346.5 baselineRmse=42.7 betterThanBaseline=false bandCoverage=0.0 %
  150 min: n=34 bias=364.9 mae=364.9 rmse=372.0 p10=250.9 p90=424.5 baselineRmse=50.4 betterThanBaseline=false bandCoverage=0.0 %
  180 min: n=34 bias=423.8 mae=423.8 rmse=428.4 p10=333.6 p90=486.2 baselineRmse=56.7 betterThanBaseline=false bandCoverage=0.0 %
  210 min: n=34 bias=446.2 mae=446.2 rmse=448.4 p10=410.3 p90=503.5 baselineRmse=61.7 betterThanBaseline=false bandCoverage=0.0 %
  240 min: n=34 bias=451.3 mae=451.3 rmse=452.5 p10=411.6 p90=498.2 baselineRmse=65.6 betterThanBaseline=false bandCoverage=0.0 %
[FAST]
[NO_MEAL]
  30 min: n=157 bias=12.2 mae=17.3 rmse=28.5 p10=-9.1 p90=61.2 baselineRmse=11.3 betterThanBaseline=false bandCoverage=79.6 %
  60 min: n=155 bias=33.3 mae=46.9 rmse=77.8 p10=-24.0 p90=169.7 baselineRmse=22.4 betterThanBaseline=false bandCoverage=79.4 %
  90 min: n=153 bias=55.0 mae=77.3 rmse=128.2 p10=-38.6 p90=284.0 baselineRmse=33.1 betterThanBaseline=false bandCoverage=79.1 %
  120 min: n=151 bias=77.3 mae=108.3 rmse=179.5 p10=-51.5 p90=395.6 baselineRmse=43.2 betterThanBaseline=false bandCoverage=78.8 %
  150 min: n=149 bias=93.3 mae=132.8 rmse=216.7 p10=-65.1 p90=456.6 baselineRmse=52.5 betterThanBaseline=false bandCoverage=63.1 %
  180 min: n=147 bias=95.1 mae=142.6 rmse=223.4 p10=-76.0 p90=474.2 baselineRmse=60.7 betterThanBaseline=false bandCoverage=61.9 %
  210 min: n=145 bias=96.2 mae=150.9 rmse=228.3 p10=-85.1 p90=483.8 baselineRmse=67.5 betterThanBaseline=false bandCoverage=60.7 %
  240 min: n=143 bias=97.5 mae=157.8 rmse=232.7 p10=-91.8 p90=485.4 baselineRmse=72.5 betterThanBaseline=false bandCoverage=59.4 %
Predictive low, bound 70 mg/dL
Events 0, detected 0, recall n/a
Alerts 0, false alerts 0, per day 0.00
Meets release gate: false

== Personal band from the train set
band-personal v1
  0 min: low 0.0, high 0.0
  30 min: low -63.3, high 9.0
  60 min: low -172.6, high 22.8
  90 min: low -282.9, high 36.9
  120 min: low -391.8, high 49.1
  150 min: low -477.2, high 59.9
  180 min: low -494.0, high 70.3
  210 min: low -498.2, high 79.2
  240 min: low -500.0, high 85.1

== Test set, personal band (out of sample)
Evaluated 192, skipped 0
[ALL]
  30 min: n=191 bias=16.9 mae=21.1 rmse=31.2 p10=-9.0 p90=57.9 baselineRmse=11.4 betterThanBaseline=false bandCoverage=82.7 %
  60 min: n=189 bias=47.7 mae=58.9 rmse=86.5 p10=-22.8 p90=160.3 baselineRmse=22.6 betterThanBaseline=false bandCoverage=82.5 %
  90 min: n=187 bias=80.3 mae=98.6 rmse=144.3 p10=-36.9 p90=269.4 baselineRmse=33.2 betterThanBaseline=false bandCoverage=81.8 %
  120 min: n=185 bias=114.7 mae=140.0 rmse=204.1 p10=-49.1 p90=384.3 baselineRmse=43.1 betterThanBaseline=false bandCoverage=81.6 %
  150 min: n=183 bias=143.8 mae=175.9 rmse=252.9 p10=-59.9 p90=439.0 baselineRmse=52.1 betterThanBaseline=false bandCoverage=83.1 %
  180 min: n=181 bias=156.9 mae=195.5 rmse=273.9 p10=-75.9 p90=484.2 baselineRmse=60.0 betterThanBaseline=false bandCoverage=83.4 %
  210 min: n=179 bias=162.7 mae=207.0 rmse=283.6 p10=-84.9 p90=494.0 baselineRmse=66.4 betterThanBaseline=false bandCoverage=82.7 %
  240 min: n=177 bias=165.5 mae=214.2 rmse=288.2 p10=-91.0 p90=494.0 baselineRmse=71.3 betterThanBaseline=false bandCoverage=83.1 %
[SLOW]
  30 min: n=34 bias=38.9 mae=38.9 rmse=41.4 p10=19.4 p90=52.0 baselineRmse=12.1 betterThanBaseline=false bandCoverage=100.0 %
  60 min: n=34 bias=113.2 mae=113.2 rmse=118.5 p10=62.6 p90=143.4 baselineRmse=23.4 betterThanBaseline=false bandCoverage=100.0 %
  90 min: n=34 bias=194.3 mae=194.3 rmse=201.4 p10=115.7 p90=240.0 baselineRmse=33.8 betterThanBaseline=false bandCoverage=100.0 %
  120 min: n=34 bias=281.0 mae=281.0 rmse=289.2 p10=177.8 p90=346.5 baselineRmse=42.7 betterThanBaseline=false bandCoverage=100.0 %
  150 min: n=34 bias=364.9 mae=364.9 rmse=372.0 p10=250.9 p90=424.5 baselineRmse=50.4 betterThanBaseline=false bandCoverage=100.0 %
  180 min: n=34 bias=423.8 mae=423.8 rmse=428.4 p10=333.6 p90=486.2 baselineRmse=56.7 betterThanBaseline=false bandCoverage=100.0 %
  210 min: n=34 bias=446.2 mae=446.2 rmse=448.4 p10=410.3 p90=503.5 baselineRmse=61.7 betterThanBaseline=false bandCoverage=100.0 %
  240 min: n=34 bias=451.3 mae=451.3 rmse=452.5 p10=411.6 p90=498.2 baselineRmse=65.6 betterThanBaseline=false bandCoverage=100.0 %
[FAST]
[NO_MEAL]
  30 min: n=157 bias=12.2 mae=17.3 rmse=28.5 p10=-9.1 p90=61.2 baselineRmse=11.3 betterThanBaseline=false bandCoverage=79.0 %
  60 min: n=155 bias=33.3 mae=46.9 rmse=77.8 p10=-24.0 p90=169.7 baselineRmse=22.4 betterThanBaseline=false bandCoverage=78.7 %
  90 min: n=153 bias=55.0 mae=77.3 rmse=128.2 p10=-38.6 p90=284.0 baselineRmse=33.1 betterThanBaseline=false bandCoverage=77.8 %
  120 min: n=151 bias=77.3 mae=108.3 rmse=179.5 p10=-51.5 p90=395.6 baselineRmse=43.2 betterThanBaseline=false bandCoverage=77.5 %
  150 min: n=149 bias=93.3 mae=132.8 rmse=216.7 p10=-65.1 p90=456.6 baselineRmse=52.5 betterThanBaseline=false bandCoverage=79.2 %
  180 min: n=147 bias=95.1 mae=142.6 rmse=223.4 p10=-76.0 p90=474.2 baselineRmse=60.7 betterThanBaseline=false bandCoverage=79.6 %
  210 min: n=145 bias=96.2 mae=150.9 rmse=228.3 p10=-85.1 p90=483.8 baselineRmse=67.5 betterThanBaseline=false bandCoverage=78.6 %
  240 min: n=143 bias=97.5 mae=157.8 rmse=232.7 p10=-91.8 p90=485.4 baselineRmse=72.5 betterThanBaseline=false bandCoverage=79.0 %
Predictive low, bound 70 mg/dL
Events 0, detected 0, recall n/a
Alerts 0, false alerts 0, per day 0.00
Meets release gate: false
""".trimStart('\n')
